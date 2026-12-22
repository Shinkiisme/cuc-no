"""The second reader: a small encoder that says what each amount in a message is and whose it is."""
import itertools, json, math, random, re, unicodedata
import torch, torch.nn as nn, torch.nn.functional as F

# EACH: what each of its people pays. SHARED: a bill its people split. UNIT and UNIT_SHARED: the same, but a price for one of several.
ROLES = ["NONE", "EACH", "SHARED", "UNIT", "UNIT_SHARED"]
NONE, EACH, SHARED, UNIT, UNIT_SHARED = range(5)
COUNT = {"một": 1, "hai": 2, "ba": 3, "bốn": 4, "năm": 5, "sáu": 6, "bảy": 7, "tám": 8, "chín": 9, "mười": 10, "mot": 1, "bon": 4, "nam": 5, "sau": 6, "bay": 7, "tam": 8}

def number(w):
    return int(w) if w.isdigit() and 0 < int(w) <= 99 else COUNT.get(w, 0)

PAD, UNK, MONEY, PERSON, START = range(5)

def fold(s):
    return "".join(c for c in unicodedata.normalize("NFD", s.lower()) if unicodedata.category(c) != "Mn").replace("đ", "d")

def label(d):
    """Works out, from the answer key, the role of every written amount and who owes it or has paid it."""
    P = d["pieces"]; money = [i for i, p in enumerate(P) if p["m"]]; val = {i: P[i]["v"] or 0 for i in money}
    role = {i: NONE for i in money}; owes = {i: set() for i in money}; paid = {i: set() for i in money}; extra = {}; vague = False
    def places(name):
        return [i for i, p in enumerate(P) if p["n"] == name] or [i for i, p in enumerate(P) if p["w"] and fold(p["w"]) in name.split()]
    rows = [(n, v, {"BILL_TOTAL": "t", "PAYMENT_CLAIM": "p"}.get(r, "o")) for n, v, r in d["want"]]
    counts = {number(p["w"]) for p in P if p["w"]} - {0}
    whole = [v for n, v, k in rows if k == "t"]; people = [(n, v, k) for n, v, k in rows if k != "t"]
    bills = []          # groups of amounts that make up one shared bill, with its sum
    for v in whole:
        at = [i for i in money if val[i] == v and role[i] == NONE]
        if at: role[at[0]] = SHARED; bills.append(([at[0]], v)); continue
        times = [i for i in money if role[i] == NONE and val[i] and v % val[i] == 0 and v // val[i] in counts and v // val[i] > 1]
        if times: role[times[0]] = UNIT_SHARED; bills.append(([times[0]], v)); continue
        loose = [i for i in money if role[i] == NONE and not any(val[i] == x for _, x, _ in people)]
        some = next((c for k in range(2, min(len(loose), 7) + 1) for c in itertools.combinations(loose, k) if sum(val[i] for i in c) == v), None)
        if some is None: vague = True; continue
        for i in some: role[i] = SHARED
        bills.append((list(some), v))
    # Nearest amount first, and an amount nobody has yet before one already taken.
    todo = [r for r in people if any(val[i] == r[1] and role[i] in (NONE, EACH) for i in money)]; rest = [r for r in people if r not in todo]
    while todo:
        best = None
        for k, (n, v, kind) in enumerate(todo):
            mine = paid if kind == "p" else owes
            for i in money:
                if val[i] != v or role[i] not in (NONE, EACH) or n in mine[i]: continue
                gap = min((abs(i - j) + (3 if j > i else 0) for j in places(n)), default=99)
                key = (bool(owes[i] - {n} or paid[i] - {n}), gap)
                if best is None or key < best[0]: best = (key, k, i)
        if best is None: vague = True; break
        _, k, i = best; n, v, kind = todo.pop(k); role[i] = EACH; (paid if kind == "p" else owes)[i].add(n)
    split = {}
    for n, v, kind in rest:
        bill = next((b for b in bills if any(abs(b[1] / k - v) <= 1 for k in range(2, 41))), None)
        fee = next((i for i in money if role[i] in (NONE, SHARED) and val[i] and not any(i in b[0] for b in bills) and any(abs(val[i] / k - v) <= 1 for k in range(2, 31))), None)
        unit = next((i for i in sorted(money, key=lambda i: min((abs(i - j) for j in places(n)), default=99)) if role[i] in (NONE, UNIT, EACH) and val[i] and v % val[i] == 0 and v // val[i] in counts), None)
        mine = paid if kind == "p" else owes
        if bill:
            for i in bill[0]: mine[i].add(n)
            split.setdefault(id(bill), (bill, []))[1].append(v)
        elif unit is not None: role[unit] = UNIT; mine[unit].add(n)
        elif fee is not None: role[fee] = SHARED; mine[fee].add(n)
        else: vague = True
    for bill, parts in split.values():
        names = owes[bill[0][0]] | paid[bill[0][0]]
        for more in range(4):
            n = len(names) + more
            if all(v in (bill[1] // n, bill[1] // n + 1) for v in parts): extra.update({i: more for i in bill[0]}); break
    return role, owes, paid, extra, vague

def features(values):
    """How each amount compares with the others: the only thing the model is told about figures."""
    known = [v or 0 for v in values]; out = []
    for i, v in enumerate(known):
        others = known[:i] + known[i + 1:]; total = sum(others)
        out.append([math.log10(v + 1) / 7, float(len(known) > 1 and v >= max(known)), float(len(others) > 1 and v == total),
                    float(v in others), float(any(o and v and v % o == 0 and 2 <= v // o <= 30 for o in others)),
                    float(any(o and v and o % v == 0 and 2 <= o // v <= 30 for o in others)), float(len(known) == 1),
                    float(len(others) > 1 and v > total)])
    return out
NF = 8

class Reader(nn.Module):
    def __init__(self, vocab, dim, layers, heads, inner, maxlen=160):
        super().__init__()
        self.words = nn.Embedding(vocab, dim); self.places = nn.Embedding(maxlen, dim)
        self.figure = nn.Linear(NF, dim); self.capital = nn.Parameter(torch.zeros(dim)); self.norm = nn.LayerNorm(dim)
        self.layers = nn.ModuleList(Layer(dim, heads, inner) for _ in range(layers))
        self.role = nn.Linear(dim, len(ROLES)); self.a = nn.Linear(dim, 256); self.b = nn.Linear(dim, 128)
        self.gap = nn.Embedding(33, 2); self.ask = nn.Linear(dim, 1); self.payer = nn.Linear(dim, 1); self.mine = nn.Linear(dim, 4); self.drop = nn.Dropout(0.1)
        nn.init.zeros_(self.gap.weight); nn.init.normal_(self.figure.weight, std=.02); nn.init.zeros_(self.figure.bias)
    def forward(self, ids, caps, figs, mask):
        n = ids.shape[1]; at = torch.arange(n, device=ids.device)
        x = self.words(ids) + self.places(at) + caps[..., None] * self.capital + self.figure(figs) * (ids == MONEY)[..., None]
        x = self.drop(self.norm(x)); m = mask[:, None, None, :]
        for layer in self.layers: x = layer(x, m)
        gap = (at[None] - at[:, None]).clamp(-16, 16) + 16          # [amount, word]
        to = self.b(x).transpose(1, 2); link = torch.stack([y @ to for y in self.a(x).chunk(2, -1)], -1) / 128 ** .5 + self.gap(gap)   # [.., owes / has paid]
        return self.role(x), link, self.ask(x[:, 0])[:, 0], self.payer(x)[..., 0], self.mine(x)

class Layer(nn.Module):
    """A post-norm BERT layer, so that pretrained weights fit."""
    def __init__(self, dim, heads, inner):
        super().__init__(); self.h = heads
        self.q = nn.Linear(dim, dim); self.k = nn.Linear(dim, dim); self.v = nn.Linear(dim, dim); self.o = nn.Linear(dim, dim)
        self.n1 = nn.LayerNorm(dim); self.f1 = nn.Linear(dim, inner); self.f2 = nn.Linear(inner, dim); self.n2 = nn.LayerNorm(dim); self.drop = nn.Dropout(0.1)
    def forward(self, x, m):
        s = lambda y: y.view(*y.shape[:2], self.h, -1).transpose(1, 2)
        y = F.scaled_dot_product_attention(s(self.q(x)), s(self.k(x)), s(self.v(x)), attn_mask=m)
        x = self.n1(x + self.drop(self.o(y.transpose(1, 2).flatten(2))))
        return self.n2(x + self.drop(self.f2(F.gelu(self.f1(x), approximate="tanh"))))

def load(paths):
    seen, out = set(), []
    for path in paths:
        for line in open(path):
            d = json.loads(line)
            if (d["set"], d["text"]) in seen: continue
            seen.add((d["set"], d["text"])); 
            for p in d["pieces"]:
                if p["w"][:1].isdigit() and len(p["w"]) > 2: p["w"] = "#"
            d["label"] = label(d); out.append(d)
    return out
