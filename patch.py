#!/usr/bin/env python3
import importlib.util
import shutil
import sys
from pathlib import Path

sys.dont_write_bytecode = True

ROOT = Path(__file__).resolve().parent
PATCHES = ROOT / "patches"
FILES = PATCHES / "files"
MARKER = ROOT / ".ftl_patched"


class PatchError(Exception):
    pass


class Source:
    def __init__(self):
        self.cache = {}

    def read(self, path):
        if path not in self.cache:
            self.cache[path] = (ROOT / path).read_text(encoding="utf-8")
        return self.cache[path]

    def write(self, path, text):
        self.cache[path] = text

    def fail(self, path, anchor, reason):
        first = anchor.strip().splitlines()[0]
        raise PatchError(f"{path}: {reason}: {first}")

    def replace(self, path, old, new, count=1):
        text = self.read(path)
        found = text.count(old)
        if found != count:
            self.fail(path, old, f"expected {count} match(es), found {found}")
        self.write(path, text.replace(old, new))

    def closing(self, text, index):
        opener = text[index]
        closer = {"(": ")", "{": "}"}[opener]
        depth = 0
        for position in range(index, len(text)):
            if text[position] == opener:
                depth += 1
            elif text[position] == closer:
                depth -= 1
                if depth == 0:
                    return position
        raise PatchError("unbalanced " + opener)

    def after_block(self, path, anchor, opener, addition):
        text = self.read(path)
        if text.count(anchor) != 1:
            self.fail(path, anchor, "anchor not unique")
        found = text.find(opener, text.index(anchor))
        if found < 0:
            self.fail(path, anchor, "block missing")
        close = self.closing(text, found + len(opener) - 1)
        end = text.index("\n", close) + 1
        self.write(path, text[:end] + addition + text[end:])

    def before(self, path, anchor, addition):
        self.replace(path, anchor, addition + anchor)

    def after(self, path, anchor, addition):
        self.replace(path, anchor, anchor + addition)

    def between(self, path, start, end, new):
        text = self.read(path)
        if text.count(start) != 1:
            self.fail(path, start, "start anchor not unique")
        begin = text.index(start)
        stop = text.find(end, begin + len(start))
        if stop < 0:
            self.fail(path, end, "end anchor missing")
        self.write(path, text[:begin] + new + text[stop:])

    def glob(self, pattern):
        return sorted(item.relative_to(ROOT).as_posix() for item in ROOT.glob(pattern))

    def commit(self):
        for path, text in self.cache.items():
            (ROOT / path).write_text(text, encoding="utf-8")


def load(script):
    spec = importlib.util.spec_from_file_location(script.stem, script)
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module


def main():
    if MARKER.exists():
        print("Already patched")
        return 0

    source = Source()
    failures = []
    for script in sorted(PATCHES.glob("[0-9]*.py")):
        try:
            load(script).apply(source)
            print(f"ok   {script.name}")
        except (PatchError, OSError) as error:
            failures.append(f"{script.name}: {error}")

    if failures:
        for failure in failures:
            print(f"FAIL {failure}", file=sys.stderr)
        return 1

    for item in FILES.rglob("*"):
        if item.is_file():
            target = ROOT / item.relative_to(FILES)
            target.parent.mkdir(parents=True, exist_ok=True)
            shutil.copyfile(item, target)

    source.commit()
    MARKER.touch()
    print("Patched")
    return 0


if __name__ == "__main__":
    sys.exit(main())
