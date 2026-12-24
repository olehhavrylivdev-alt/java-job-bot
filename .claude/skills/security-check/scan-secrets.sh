#!/bin/bash
# Looks for keys and tokens with the same gitleaks image as CI, but before the push: the repository is
# public, so what CI finds is already leaked. Ignored files such as .env are not read.
# Usage: scan-secrets.sh staged    what the next commit would add
#        scan-secrets.sh history   every commit, as in CI
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/../../.."

case "${1:-}" in
  staged | history) ;;
  *) echo "usage: $0 staged|history" >&2; exit 2 ;;
esac

# Take the image from the workflow, so the two cannot drift apart.
image=$(grep -oE 'ghcr\.io/gitleaks/gitleaks:[^ ]+' .github/workflows/ci.yml | head -n 1 || true)
[ -n "$image" ] || { echo "ERROR: no gitleaks image in ci.yml" >&2; exit 2; }

if [ "$1" = staged ]; then
  # Git runs here, not in the container: every worktree has its own index. Only the added lines go in,
  # and a failing git fails the pipeline. A UTF-16 file looks binary to git, so print it as text and
  # drop the zero bytes.
  status=0
  git diff --cached --text --unified=0 --no-color --no-ext-diff --no-textconv |
    tr -d '\000' | sed -n 's/^+//p' |
    docker run --rm -i "$image" stdin --redact --verbose || status=$?
  # The findings carry no file name, because gitleaks only gets the lines.
  [ "$status" = 0 ] || { echo "Scan failed. Staged files:" >&2; git diff --cached --name-only >&2; }
  exit "$status"
fi

# In a linked worktree .git is a file that points outside the mounted checkout. gitleaks then reads
# nothing and still exits 0, so refuse instead of reporting a clean scan.
[ -d .git ] || { echo "ERROR: linked worktree, run history in the main checkout: it reads this branch too" >&2; exit 2; }

# Git Bash on Windows would rewrite /repo to a Windows path.
root=$(pwd -W 2> /dev/null || pwd)
MSYS_NO_PATHCONV=1 docker run --rm -v "$root:/repo:ro" "$image" git --redact --verbose /repo

# That scan reads git's own log, where a UTF-16 file shows only as binary and a merge has no diff.
# Read the log again as text, with what each merge added.
git log --all --patch --diff-merges=first-parent --text --unified=0 --no-color --no-ext-diff --no-textconv |
  tr -d '\000' | sed -n 's/^+//p' |
  docker run --rm -i "$image" stdin --redact --verbose ||
  {
    status=$?
    echo "To find the commit: git log --all -p --diff-merges=first-parent --text | tr -d '\\000' | less" >&2
    exit "$status"
  }
