#!/usr/bin/env python3
"""Compute the next semantic version for a release from the latest tag.

Prints the plain version, e.g. ``1.2.3``, to stdout — the release workflow in
``.github/workflows/release.yml`` uses that to build the package, tag it and create the
GitHub release, so the manifest's ``version`` never has to be edited by hand.

The latest tag that looks like ``vMAJOR.MINOR.PATCH`` is the base; with no such tag the
version is ``1.0.0``. Usage:

    plugin_version.py [major|minor|patch]
"""
import re
import subprocess
import sys

TAG_PATTERN = re.compile(r'v([0-9]+)\.([0-9]+)\.([0-9]+)')


def latest_tag(repo='.'):
    """Return the newest version tag in the repository, or None when there is none."""
    out = subprocess.check_output(['git', '-C', repo, 'tag', '--sort=-creatordate'], text=True)
    for line in out.splitlines():
        tag = line.strip()
        if TAG_PATTERN.fullmatch(tag):
            return tag
    return None


def next_version(tag, bump):
    """Return the next version for a tag, e.g. next_version('v1.2.3', 'patch') -> '1.2.4'."""
    match = TAG_PATTERN.fullmatch(tag)
    if match is None:
        raise ValueError(f'Not a version tag: {tag!r}')
    major, minor, patch = (int(match.group(i)) for i in (1, 2, 3))
    if bump == 'major':
        return f'{major + 1}.0.0'
    if bump == 'minor':
        return f'{major}.{minor + 1}.0'
    if bump == 'patch':
        return f'{major}.{minor}.{patch + 1}'
    raise ValueError(f'Unknown bump {bump!r}, expected major, minor or patch')


def main(argv=None):
    args = sys.argv[1:] if argv is None else argv
    bump = args[0].lower() if args else 'patch'
    if bump not in ('major', 'minor', 'patch'):
        raise SystemExit(f'Unknown bump {bump!r}, expected major, minor or patch')
    tag = latest_tag()
    print('1.0.0' if tag is None else next_version(tag, bump))
    return 0


if __name__ == '__main__':
    raise SystemExit(main())
