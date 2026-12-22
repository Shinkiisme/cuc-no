"""Puts the second reader next to the rules: where they differ, the line becomes a question."""
import collections
from model import *

TITLE = re.compile(r"^(anh|chi|em|co|chu|bac|ban|be|ong|ba|thay|ms\.?|mr\.?|a|c|e) +(?=\w)")
def plain(name): return name and TITLE.sub("", name)

def outcome(d, bad=None, lost=False):
    """The same marking as MessageScore.kt."""
    got = [(n, v, k, q or (bad[i] if bad else False) or (lost and k != "PAYMENT_CLAIM")) for i, (n, v, k, q) in enumerate(d["got"])]
    if lost and not got: got = [(None, None, "OBLIGATION", True)]
    asked = any(q and (k != "PAYMENT_CLAIM" or v is None or (bad and i < len(bad) and bad[i])) for i, (n, v, k, q) in enumerate(got))
    C = collections.Counter; kinds = ("OBLIGATION", "PAYMENT_CLAIM", "REMAINING_CHECK", "BILL_TOTAL")
    row = lambda x: (None if x[2] == "BILL_TOTAL" else plain(x[0]), x[1], x[2])
    every = C(row(x) for x in got if x[1] is not None and x[2] in kinds and (x[0] or x[2] == "BILL_TOTAL"))
    sure = C(row(x) for i, x in enumerate(got) if x[1] is not None and (x[0] or x[2] == "BILL_TOTAL") and x[2] in kinds and (not x[3] or (x[2] == "PAYMENT_CLAIM" and not (bad and i < len(bad) and bad[i]))))
    want = C((None if k == "BILL_TOTAL" else plain(n), v, k) for n, v, k in d["want"])
    if sure - want or ((want - every) and not asked) or (d["ask"] and not asked): return "WRONG"
    return "ASKED" if (want - every) or asked != d["ask"] or (every - want) else "RIGHT"

def people(P):
    """Everybody an amount could belong to: saved people by name, and words that may be an unsaved name."""
    who = {}
    for j, p in enumerate(P):
        if p["n"]: who.setdefault(p["n"], []).append(j)
    for j, p in enumerate(P):
        if p["w"] and p["w"][0].isalpha(): who.setdefault(("word", fold(p["w"])), []).append(j)
    return who

def howmany(P, i, at):
    """The count that goes with unit price [i] for the person at [at]: the first number after them, or the nearest."""
    near = [j for j, p in enumerate(P) if p["w"] and number(p["w"])]
    after = [j for j in near if at < j and not any(P[k]["n"] for k in range(at + 1, j))]
    pick = after[0] if after and at >= 0 else min(near, key=lambda j: abs(j - i)) if near else None
    return number(P[pick]["w"]) if pick is not None else 0

HEADS = {"người", "đứa", "bạn", "ng", "nguoi", "dua", "ban", "mạng", "anh em", "nhà", "phòng"}
def heads(P):
    """"9 đứa", "4 người": how many people the message says there are; 0 when it does not say."""
    said = [number(p["w"]) for p, q in zip(P, P[1:]) if p["w"] and q["w"] in HEADS and number(p["w"]) > 1]
    said += [number(q["w"]) for p, q in zip(P, P[1:]) if p["w"] in ("chia", "share") and q["w"] and number(q["w"]) > 1]
    return max(said, default=0)

THINGS = set("ly cái suất phần tô bát chén ổ lon chai vé cốc hộp cai suat phan giờ h kg đêm bữa món con gói trái quả cuốn hũ dĩa đĩa thùng xiên viên cây miếng chiếc combo ký kí cân khối tiếng".split())
def forone(P, i):
    """"45k một bát", "mỗi vé 80k": the figure is the price of one, and more than one was bought."""
    w = lambda j: P[j]["w"] if 0 <= j < len(P) else ""
    one = ("một", "1", "mỗi", "/", "mot", "moi")
    return (w(i + 1) in one and w(i + 2) in THINGS or w(i - 2) in one and w(i - 1) in THINGS) and any(p["w"] and number(p["w"]) > 1 for p in P)

def compose(d, ans, cut=.5):
    """The lines the second reader would write by itself, each with how sure it is."""
    r, l, a, y, me = ans; P = d["pieces"]; money = [i for i, p in enumerate(P) if p["m"]]; who = people(P); out = []; groups = {}
    payers = {n for n, at in who.items() if max(float(y[j + 1]) for j in at) > .5}
    def named(i, channel, but=()):
        scores = {n: max(float(l[i + 1, j + 1, channel]) for j in at) for n, at in who.items()}
        names = []
        for n in sorted((n for n, s in scores.items() if s > cut and n not in but), key=lambda n: who[n][0]):
            # "Ngọc Anh", not saved: two words side by side are one name.
            if isinstance(n, tuple) and names and isinstance(names[-1][0], tuple) and who[n][0] == names[-1][1] + 1: names[-1] = (("word", names[-1][0][1] + " " + n[1]), who[n][0])
            else: names.append((n, who[n][0]))
        return [(n[1] if isinstance(n, tuple) else n, at) for n, at in names], min((max(s, 1 - s) for s in scores.values()), default=1.)
    for i in money:
        role = int(r[i + 1].argmax()); sure = float(r[i + 1, role]); v = P[i]["v"] or 0
        if role == NONE: continue
        owes, s1 = named(i, 0, payers if role in (SHARED, UNIT_SHARED) else ()); paid, s2 = named(i, 1); sure = min(sure, s1, s2)
        if role in (EACH, SHARED) and forone(P, i) or role in (EACH, UNIT) and any(n in payers or ("word", n) in payers for n, _ in owes): sure = 0.
        if role in (SHARED, UNIT_SHARED):
            if role == UNIT_SHARED: k = howmany(P, i, -1); v *= max(k, 1); sure = sure if k else 0.
            g = groups.setdefault(tuple(n for n, _ in owes), [0, sure, [], paid]); g[0] += v; g[1] = min(g[1], sure); g[2].append(i); continue
        if not owes and not paid: out.append((None, v, "OBLIGATION", 0.))
        for names, kind in ((owes, "OBLIGATION"), (paid, "PAYMENT_CLAIM")):
            for n, at in names:
                k = howmany(P, i, at) if role == UNIT else 1
                out.append((n, v * max(k, 1), kind, sure if k else 0.))
    # "20k + 12k = 32k": a figure that is the sum of the same person's others is their total.
    for o in [o for o in out if o[2] == "OBLIGATION"]:
        parts = [q[1] for q in out if q is not o and q[0] == o[0] and q[2] == "OBLIGATION"]
        if not groups and len(parts) > 1 and sum(parts) == o[1]: out[out.index(o)] = (None, o[1], "BILL_TOTAL", o[3]); break
    for names, (whole, sure, at, paid) in groups.items():
        out.append((None, whole, "BILL_TOTAL", sure))
        if not names: continue
        m = me[at[0] + 1]; k = len(names) + int(m.argmax()); said = heads(P)
        if said > len(names) and len(groups) == 1: k = said
        else: sure = min(sure, float(m.max()))
        # "150k, mỗi đứa 50": the parts are already written out.
        if any(o[0] in names and o[2] == "OBLIGATION" and abs(o[1] - whole // k) <= 1000 for o in out if o[1]): continue
        for x, n in enumerate(names): out.append((n, whole // k + (x < whole % k), "OBLIGATION", sure))
    return out, a, payers

def gaps(d, lines, payers):
    """A total that is not the sum of the parts, or more than one total."""
    owed = sum(v or 0 for n, v, k, _ in lines if k != "BILL_TOTAL"); whole = [v for n, v, k, _ in lines if k == "BILL_TOTAL"]
    return len(whole) > 1 or bool(whole and owed > whole[0] + 1)

def same_row(x): return (None if x[2] == "BILL_TOTAL" else plain(x[0]), x[1], "OBLIGATION" if x[2] == "REMAINING_CHECK" else x[2])

def alone(d, ans, sure_at=0., ask_at=.5, rules=False, check=True, agree_at=0.):
    """Marks the second reader's own lines. With [rules], a line the rules also have, without a question, needs no certainty."""
    lines, a, payers = compose(d, ans); a = 1. if check and gaps(d, lines, payers) else a
    same = collections.Counter(same_row(x) for x in d["got"] if x[1] is not None and not (x[3] and x[2] != "PAYMENT_CLAIM")) if rules else {}
    got = [[n, v, k, (s < sure_at and not (same and same.get(same_row((n, v, k)), 0) > 0 and s >= agree_at)) or (a > ask_at and k != "PAYMENT_CLAIM")] for n, v, k, s in lines]
    if not got and (a > ask_at or rules and any(x[2] != "BILL_TOTAL" for x in d["got"])): got = [[None, None, "OBLIGATION", True]]
    return outcome(dict(d, got=got), [q for *_, q in got], False)
