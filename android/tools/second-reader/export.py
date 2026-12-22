"""Writes a trained model as the file SecondReader.kt reads: bytes with one scale per row."""
import struct, sys
from model import *

def save(state, words, heads, path):
    layers = 1 + max(int(k.split(".")[1]) for k in state if k.startswith("layers."))
    with open(path, "wb") as f:
        i = lambda *v: f.write(struct.pack(">%di" % len(v), *v)); fl = lambda t: f.write(t.detach().float().cpu().numpy().astype(">f4").tobytes())
        def floats(t): i(t.numel()); fl(t.flatten())
        def table(name):
            w = state[name + ".weight"].float().cpu(); s = (w.abs().amax(1) / 127).clamp_min(1e-9); i(*w.shape); fl(s)
            f.write((w / s[:, None]).round().clamp(-127, 127).to(torch.int8).numpy().tobytes())
            plus = state.get(name + ".bias"); f.write(bytes([plus is not None]))
            if plus is not None: fl(plus)
        def norm(name): floats(state[name + ".weight"]); floats(state[name + ".bias"])
        i(0x43554E4F, heads, layers, len(words))
        for w in words: b = w.encode(); f.write(struct.pack(">H", len(b)) + b)
        table("words"); table("places"); table("figure"); floats(state["capital"]); norm("norm")
        for k in range(layers):
            for t in ("q", "k", "v", "o"): table(f"layers.{k}.{t}")
            norm(f"layers.{k}.n1"); table(f"layers.{k}.f1"); table(f"layers.{k}.f2"); norm(f"layers.{k}.n2")
        table("role"); table("a"); table("b"); floats(state["gap.weight"]); table("ask"); table("payer"); table("mine")

if __name__ == "__main__":
    saved = torch.load(sys.argv[1], weights_only=False); save(saved["net"][0], saved["words"], 12, sys.argv[2])
