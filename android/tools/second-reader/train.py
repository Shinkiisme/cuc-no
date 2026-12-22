"""Trains the second reader. Usage: train.py DATA.jsonl --test SET [--layers N] [--save FILE]"""
import argparse, time
from model import *

SAME = [["chuyển", "ck", "gửi", "bank", "chuyển khoản", "trả"], ["mỗi người", "mỗi đứa", "mỗi bạn", "mỗi đầu người", "một người", "ai cũng"],
    ["chia", "chia đều", "share", "chia nhau"], ["tổng", "tổng cộng", "hết", "tổng bill", "tất cả"], ["nợ", "còn nợ", "thiếu", "còn thiếu"],
    ["mình", "tui", "tớ", "tao", "em", "anh", "chị"], ["mọi người", "cả nhà", "tụi bây", "mấy bạn", "ae", "các bạn", "team"], ["với", "và", "cùng", ","],
    ["không", "ko", "k", "hông", "hok"], ["rồi", "r", "xong", "rùi"], ["nha", "nhé", "nhe", "ạ", "á", "nghen", "đi"], ["đã", "vừa", "mới"],
    ["ứng", "trả trước", "ứng trước", "thanh toán"], ["trà sữa", "cơm", "phở", "bún bò", "cà phê", "bánh mì", "lẩu", "pizza", "nước", "trà đào", "gà rán", "bia", "xăng", "vé xem phim", "taxi", "quà"]]
FILL = ["nha", "nhé", "ạ", "nè", "đi", "luôn", "á", "ơi", "hihi", "haha", "nghen", "nhen", "ha"]
START_WITH = ["mọi người ơi", "cả nhà ơi ,", "ê", "tiền hôm qua :", "chốt nha", "alo", "nhắc nhẹ", "chào cả nhà ,", "tiền ăn nè :", "hôm nay"]
NAMES = ["an", "bình", "cường", "duy", "đức", "giang", "hải", "hùng", "hương", "khánh", "lam", "long", "mai", "nam", "nga", "ngọc", "nhi", "phúc", "quang", "sơn", "tâm", "thư", "trâm", "tú", "uyên", "việt", "xuân", "hân", "châu", "tiên"]
LOOK = {}
for g in SAME:
    for w in g: LOOK.setdefault(tuple(w.split()), []).append(g)

def word(w, c=False): return {"w": w, "c": c, "m": False, "v": None, "n": None}

def marked(d):
    role, owes, paid, extra, _ = d["label"]
    return [dict(p, r=role.get(i), l=owes.get(i), q=paid.get(i), s=extra.get(i)) for i, p in enumerate(d["pieces"])]

def change(d, rng):
    """A new message with the same answer: other words, other spelling, other marks."""
    P = marked(d)
    out = []; i = 0
    while i < len(P):
        p = P[i]; done = False
        if p["w"] and rng.random() < .25:
            for n in (3, 2, 1):
                key = tuple(q["w"] for q in P[i:i + n])
                if len(key) == n and key in LOOK:
                    new = rng.choice(rng.choice(LOOK[key])).split()
                    out += [word(w, p["c"] and k == 0) for k, w in enumerate(new)]; i += n; done = True; break
        if not done: out.append(p); i += 1
    if rng.random() < .3: out.insert(rng.randrange(len(out) + 1), word(rng.choice(FILL)))
    if rng.random() < .15: out = [word(w) for w in rng.choice(START_WITH).split()] + out
    if rng.random() < .2:   # somebody not saved in the app
        who = [p["n"] for p in out if p["n"]]
        if who:
            n = rng.choice(who); new = rng.choice(NAMES)
            for p in out:
                if p["n"] == n: p["w"] = new; p["n"] = None; p["was"] = n
    marks = rng.random()
    if marks < .1: out = [p for p in out if p["w"] not in (",", ".", ";", ":", "!", "-", "|")]
    elif marks < .25:
        a, b = rng.sample([",", ";", "\n", ".", "+", "|", "/"], 2)
        out = [dict(p, w=b) if p["w"] == a else p for p in out]
    if rng.random() < .25: out = [dict(p, w=fold(p["w"])) for p in out]
    if rng.random() < .25: out = [dict(p, c=False) for p in out]
    elif rng.random() < .05: out = [dict(p, c=True) for p in out]
    return out

def encode(d, vocab, rng=None, pieces=None):
    if pieces is None:
        pieces = marked(d)
    P = pieces[:150]; ids = [START]; caps = [0.]; figs = [[0.] * NF]; role = [-1]
    money = [p for p in P if p["m"]]; f = dict(zip(map(id, money), features([p["v"] for p in money])))
    for p in P:
        if p["m"]: ids.append(MONEY)
        elif p["n"]: ids.append(PERSON)
        else:
            w = vocab.get(p["w"], vocab.get(fold(p["w"]), UNK)); ids.append(UNK if rng and rng.random() < .04 else w)
        caps.append(float(p["c"])); figs.append(f.get(id(p), [0.] * NF)); role.append(p["r"] if p["m"] else -1)
    rows = []       # (amount place, places of one person, does it belong to them)
    who = {}
    for j, p in enumerate(P):
        n = p["n"] or p.get("was")
        if n: who.setdefault(n, []).append(j + 1)
    for i, p in enumerate(P):
        if not p["m"]: continue
        named = {}
        for j, q in enumerate(P):
            if q["m"]: continue
            n = q["n"] or q.get("was")
            if n: named.setdefault(n, []).append(j + 1)
            elif q["w"] and q["w"][0].isalpha():
                owner = next((n for n in p["l"] | p["q"] if n not in who and fold(q["w"]) in n.split()), None)
                named.setdefault(owner or ("word", fold(q["w"])), []).append(j + 1)
        rows += [(i + 1, places, (float(n in p["l"]), float(n in p["q"]))) for n, places in named.items()]
    payer = d.get("payer") and fold(d["payer"])
    pay = [float(bool(payer) and ((p["n"] or p.get("was")) == payer or fold(p["w"]) == payer)) for p in P]
    own = [-1] + [-1 if not p["m"] or p["s"] is None else p["s"] for p in P]
    return ids, caps, figs, role, rows, float(d["ask"]), [0.] + pay, d["label"][-1], own

def batch(items, dev):
    n = max(len(x[0]) for x in items); fill = lambda v, z: v + [z] * (n - len(v))
    t = lambda k, z, ty: torch.tensor([fill(x[k], z) for x in items], dtype=ty, device=dev)
    ids = t(0, PAD, torch.long); return ids, t(1, 0., torch.float), t(2, [0.] * NF, torch.float), ids != PAD, t(3, -1, torch.long), t(6, 0., torch.float), t(8, -1, torch.long)

def pair_scores(link, items):
    """One score per amount and person; a person named twice counts by their best place."""
    b, a, w, g, y, keep = [], [], [], [], [], []; k = 0
    for x, it in enumerate(items):
        for i, places, yes in it[4]:
            for j in places: b.append(x); a.append(i); w.append(j); g.append(k)
            y.append(yes); keep.append(not it[7]); k += 1
    if k == 0: return None
    dev = link.device; s = link[b, a, w]; g = torch.tensor(g, device=dev)
    top = torch.full((k, 2), -1e4, device=dev, dtype=s.dtype).scatter_reduce(0, g[:, None].expand(-1, 2), s, "amax")
    return top, torch.tensor(y, device=dev), torch.tensor(keep, device=dev)

def like(out, teachers, ids, caps, figs, mask):
    """How far the answers are from what the bigger models say about the same message."""
    with torch.no_grad(): T = [t(ids, caps, figs, mask) for t in teachers]
    money = ids == MONEY; words = mask & ~money; pair = money[:, :, None] & words[:, None, :]; loss = 0.
    soft = lambda k: sum(t[k].float().softmax(-1) for t in T) / len(T); sig = lambda k: sum(t[k].float().sigmoid() for t in T) / len(T)
    if money.any():
        for k in (0, 4): loss = loss - (soft(k)[money] * out[k][money].log_softmax(-1)).sum(-1).mean()
        loss = loss + 3 * F.binary_cross_entropy_with_logits(out[1][pair], sig(1)[pair])
    return loss + F.binary_cross_entropy_with_logits(out[2], sig(2)) + .5 * F.binary_cross_entropy_with_logits(out[3][mask], sig(3)[mask])

def loss_of(net, items, dev, teachers=()):
    ids, caps, figs, mask, role, pay, own = batch(items, dev); out = net(ids, caps, figs, mask); r, link, ask, payer, me = out
    if teachers: return like(out, teachers, ids, caps, figs, mask) + .3 * loss_of_labels(items, dev, role, pay, own, mask, *out)
    return loss_of_labels(items, dev, role, pay, own, mask, *out)

def loss_of_labels(items, dev, role, pay, own, mask, r, link, ask, payer, me):
    clear = torch.tensor([not x[7] for x in items], device=dev)
    loss = F.binary_cross_entropy_with_logits(ask, torch.tensor([x[5] for x in items], device=dev))
    role = torch.where(clear[:, None], role, torch.full_like(role, -1))
    if (role >= 0).any(): loss = loss + F.cross_entropy(r.flatten(0, 1), role.flatten(), ignore_index=-1, label_smoothing=.03)
    p = pair_scores(link, items)
    if p is not None and p[2].any(): loss = loss + 3 * F.binary_cross_entropy_with_logits(p[0][p[2]], p[1][p[2]])
    if (own >= 0).any(): loss = loss + .5 * F.cross_entropy(me[own >= 0], own[own >= 0], label_smoothing=.03)
    return loss + .5 * F.binary_cross_entropy_with_logits(payer[mask], pay[mask])

@torch.no_grad()
def answers(nets, D, vocab, dev):
    out = []
    for net in nets: net.eval()
    for s in range(0, len(D), 64):
        items = [encode(d, vocab) for d in D[s:s + 64]]; ids, caps, figs, mask, *_ = batch(items, dev)
        rs = [net(ids, caps, figs, mask) for net in nets]
        r = sum(x[0].softmax(-1) for x in rs) / len(nets); l = sum(x[1].sigmoid() for x in rs) / len(nets); a = sum(x[2].sigmoid() for x in rs) / len(nets)
        y = sum(x[3].sigmoid() for x in rs) / len(nets); me = sum(x[4].softmax(-1) for x in rs) / len(nets)
        for x, d in enumerate(D[s:s + 64]): out.append((r[x].cpu(), l[x].cpu(), float(a[x]), y[x].cpu(), me[x].cpu()))
    return out

def start(base, layers, words, dev):
    """Takes the first layers of a pretrained encoder and one vector for every word we know."""
    from transformers import AutoModel, AutoTokenizer
    tok = AutoTokenizer.from_pretrained(base); m = AutoModel.from_pretrained(base).eval(); c = m.config; E = m.embeddings
    net = Reader(len(words) + 5, c.hidden_size, layers, c.num_attention_heads, c.intermediate_size)
    with torch.no_grad():
        W = E.word_embeddings.weight; vec = [W[tok(w if w != "\n" else ";", add_special_tokens=False)["input_ids"] or [tok.unk_token_id]].mean(0) for w in words]
        type_ = E.token_type_embeddings.weight[0]
        net.words.weight[5:] = torch.stack(vec) + type_; net.words.weight[START] = W[tok.cls_token_id] + type_; net.words.weight[UNK] = W[tok.unk_token_id] + type_
        for at, w in ((MONEY, "50.000"), (PERSON, "Linh")): net.words.weight[at] = W[tok(w, add_special_tokens=False)["input_ids"]].mean(0) + type_
        shift = 2 if c.model_type == "xlm-roberta" else 0
        net.places.weight[:] = E.position_embeddings.weight[shift:shift + net.places.weight.shape[0]]; net.norm.load_state_dict(E.LayerNorm.state_dict())
        for a, b in zip(net.layers, m.encoder.layer):
            for x, y in ((a.q, b.attention.self.query), (a.k, b.attention.self.key), (a.v, b.attention.self.value), (a.o, b.attention.output.dense), (a.n1, b.attention.output.LayerNorm),
                         (a.f1, b.intermediate.dense), (a.f2, b.output.dense), (a.n2, b.output.LayerNorm)): x.load_state_dict(y.state_dict())
    return net.to(dev)

SYLLABLE = re.compile(r"(ngh|ng|nh|ch|gh|gi|kh|ph|th|tr|qu|[bcdghklmnprstvxđ])?[aeiouyăâêôơưàáảãạằắẳẵặầấẩẫậèéẻẽẹềếểễệìíỉĩịòóỏõọồốổỗộờớởỡợùúủũụừứửữựỳýỷỹỵ]{1,3}(ch|ng|nh|[cmnpt])?")
def syllables(base):
    """Every Vietnamese syllable the pretrained encoder knows as one word."""
    from transformers import AutoTokenizer
    return {unicodedata.normalize("NFC", w[1:]) for w in AutoTokenizer.from_pretrained(base).get_vocab() if w[:1] == "▁" and SYLLABLE.fullmatch(w[1:])}

def vocabulary(D, extra=()):
    words = {w for g in SAME for x in g for w in x.split()} | set(FILL) | {w for x in START_WITH for w in x.split()} | set(NAMES) | set(extra)
    words |= {p["w"] for d in D for p in d["pieces"] if p["w"]}
    return sorted(words | {fold(w) for w in words})

def fit(D, words, a, dev, seed=0, teachers=()):
    torch.manual_seed(seed); rng = random.Random(seed); vocab = {w: i + 5 for i, w in enumerate(words)}
    net = start(a.base, a.layers, words, dev); new = [p for n, p in net.named_parameters() if not n.startswith(("layers", "words", "places", "norm"))]
    old = [p for n, p in net.named_parameters() if n.startswith(("layers", "words", "places", "norm"))]
    opt = torch.optim.AdamW([{"params": old, "lr": a.lr}, {"params": new, "lr": a.lr * 10}], weight_decay=.01)
    steps = a.epochs * (len(D) // a.batch + 1); plan = torch.optim.lr_scheduler.OneCycleLR(opt, [a.lr, a.lr * 10], total_steps=steps + 1, pct_start=.1)
    for e in range(a.epochs):
        net.train(); order = D[:]; rng.shuffle(order)
        for s in range(0, len(order), a.batch):
            items = []
            for d in order[s:s + a.batch]: items.append(encode(d, vocab, rng, change(d, rng) if rng.random() < .85 else None))
            with torch.autocast("cuda", torch.bfloat16): loss = loss_of(net, items, dev, teachers)
            opt.zero_grad(); loss.backward(); nn.utils.clip_grad_norm_(net.parameters(), 1.); opt.step(); plan.step()
    return net, vocab

if __name__ == "__main__":
    ap = argparse.ArgumentParser(); ap.add_argument("data", nargs="+"); ap.add_argument("--hold", nargs="*", default=[], help="sets kept out of training"); ap.add_argument("--fold", type=int, default=0, help="messages also kept out")
    ap.add_argument("--base", default="intfloat/multilingual-e5-small"); ap.add_argument("--layers", type=int, default=4); ap.add_argument("--teachers", type=int, default=3); ap.add_argument("--epochs", type=int, default=25)
    ap.add_argument("--lr", type=float, default=1e-4); ap.add_argument("--batch", type=int, default=32); ap.add_argument("--save", required=True)
    a = ap.parse_args(); dev = "cuda"; D = load(a.data); t = time.time()
    new = [d for d in D if d["set"].startswith("written")]; random.Random(7).shuffle(new)
    held = {d["text"] for d in D if d["set"] in a.hold} | {d["text"] for d in new[:a.fold]}; train = [d for d in D if d["text"] not in held]; words = vocabulary(train, syllables(a.base))
    big = argparse.Namespace(**{**vars(a), "layers": 6}); teachers = [fit(train, words, big, dev, s)[0].eval() for s in range(1, a.teachers + 1)]; print("teachers %.0fs" % (time.time() - t), flush=True)
    a.epochs *= 2; net, vocab = fit(train, words, a, dev, 0, teachers); print("trained on", len(train), "%.0fs" % (time.time() - t), flush=True)
    answer = {s: ([d for d in D if d["set"] == s], ) for s in a.hold}
    if a.fold: answer["fold"] = (new[:a.fold],)
    torch.save({k: (T, answers([net], T, vocab, dev)) for k, (T,) in answer.items()}, a.save + ".answers"); torch.save({"net": [net.state_dict()], "words": words}, a.save)
