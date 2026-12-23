"""split_onnx.py a.onnx b.onnx out_dir a_name b_name

Stores the weights two ONNX files share only once: writes out_dir/weights.onnx and what is left of each file. The bytes
of weights.onnx followed by those of a rest are the whole model again, because protobuf merges a repeated graph field.
"""
import sys

GRAPH, NODE, OP_TYPE, INITIALIZER = 7, 1, 4, 5


def varint(data, i):
    n = shift = 0
    while True:
        byte = data[i]
        i += 1
        n |= (byte & 127) << shift
        shift += 7
        if byte < 128:
            return n, i


def fields(data):
    """(number, raw bytes, content) of every field; content only for the ones with a length."""
    i = 0
    while i < len(data):
        start = i
        key, i = varint(data, i)
        content = None
        if key & 7 == 0:
            _, i = varint(data, i)
        elif key & 7 == 2:
            size, i = varint(data, i)
            content = data[i:i + size]
            i += size
        else:
            i += {1: 8, 5: 4}[key & 7]
        yield key >> 3, data[start:i], content


def is_weight(number, raw, content):
    return number == INITIALIZER or (
        number == NODE and len(raw) > 1000 and any(n == OP_TYPE and c == b"Constant" for n, _, c in fields(content)))


def graph(items):
    body, size, head = b"".join(items), sum(map(len, items)), b"\x3a"
    while size > 127:
        head += bytes([size & 127 | 128])
        size >>= 7
    return head + bytes([size]) + body


def main(a, b, out, *names):
    files = [list(fields(open(p, "rb").read())) for p in (a, b)]
    graphs = [[f for n, _, c in file if n == GRAPH for f in fields(c)] for file in files]
    shared = {raw for n, raw, c in graphs[0] if is_weight(n, raw, c)} & {raw for _, raw, _ in graphs[1]}
    open(f"{out}/weights.onnx", "wb").write(graph([raw for _, raw, _ in graphs[0] if raw in shared]))
    for name, file, inside in zip(names, files, graphs):
        top = b"".join(raw for n, raw, _ in file if n != GRAPH)
        open(f"{out}/{name}.onnx", "wb").write(top + graph([raw for _, raw, _ in inside if raw not in shared]))


if __name__ == "__main__":
    main(*sys.argv[1:])
