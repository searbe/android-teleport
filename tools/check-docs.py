#!/usr/bin/env python3
"""Cheap docs checks for Teleport: front matter, word limits, relative links. See docs/guides/writing-docs.md."""
import re, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
LIMITS = {"spec": 1000, "plan": 800, "current": 1000, "decision": 600, "guide": 1000, "debt": 1000}
STATUSES = {"spec": {"proposed", "building", "shipped", "dropped"},
            "plan": {"implementing", "implemented", "superseded"}}
LINK = re.compile(r"\[[^\]]*\]\(([^)\s#]+)(?:#[^)]*)?\)")


def words(text):
    text = re.sub(r"^---\n.*?\n---\n", "", text, flags=re.S)
    return len(text.split())


def front_matter(text):
    m = re.match(r"^---\n(.*?)\n---\n", text, re.S)
    if not m:
        return None
    return dict(re.findall(r"^(\w+):[ \t]*(\S*)", m.group(1), re.M))


def check():
    errors = []
    def err(p, msg): errors.append(f"{p.relative_to(ROOT)}: {msg}")

    for p in sorted((ROOT / "docs").rglob("*.md")):
        text = p.read_text()
        fm = front_matter(text)
        if p.name == "_template.md":
            pass
        elif fm is None or "kind" not in fm:
            err(p, "missing front matter `kind`")
        else:
            kind = fm["kind"]
            if kind in STATUSES and fm.get("status") not in STATUSES[kind]:
                err(p, f"status must be one of {sorted(STATUSES[kind])}")
            if kind == "plan" and fm.get("status") in {"implemented", "superseded"} and not fm.get("frozen_at"):
                err(p, "frozen plan needs `frozen_at`")
            limit = LIMITS.get(kind)
            if limit and words(text) > limit:
                err(p, f"{words(text)} words, limit {limit} for `{kind}`")
        errors.extend(check_links(p, text))

    skip = {"worktrees", "build", ".gradle", ".venv"}
    for p, limit in [(ROOT / "AGENTS.md", 400), (ROOT / "CLAUDE.md", 400)] + \
            [(q, 200) for q in ROOT.rglob("CLAUDE.md") if q.parent != ROOT and not skip & set(q.parts)] + \
            [(q, 600) for q in (ROOT / ".claude").glob("*/**/*.md") if "worktrees" not in q.parts] + \
            [(q, 1500) for q in (ROOT / "wiki").rglob("*.md")]:
        text = p.read_text()
        if words(text) > limit:
            err(p, f"{words(text)} words, limit {limit}")
        errors.extend(check_links(p, text))

    # descriptions load in every session, so they stay short
    for p in list((ROOT / ".claude").glob("skills/*/SKILL.md")) + list((ROOT / ".claude").glob("agents/*.md")):
        m = re.search(r"^description:[ \t]*(.*)$", p.read_text(), re.M)
        if m and len(m.group(1).split()) > 60:
            err(p, f"description is {len(m.group(1).split())} words, limit 60")
    return errors


def check_links(p, text):
    out = []
    for target in LINK.findall(text):
        if re.match(r"^[a-z]+:", target):
            continue
        if not (p.parent / target).exists():
            out.append(f"{p.relative_to(ROOT)}: broken link {target}")
    return out


if __name__ == "__main__":
    errors = check()
    for e in errors:
        print(e)
    print(f"check-docs: {len(errors)} problem(s)" if errors else "check-docs: ok")
    sys.exit(1 if errors else 0)
