#!/bin/bash
# Looks for keys and tokens with the same gitleaks image as CI, but before the push: the repository is
# public, so what CI finds is already leaked. Ignored files such as .env are not read.
# Usage: scan-secrets.sh staged    what the next commit would add
#        scan-secrets.sh history   every commit, as in CI
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/../../.."

case "${1:-}" in
  staged) mode=(--pre-commit --staged) ;;
  history) mode=() ;;
  *) echo "usage: $0 staged|history" >&2; exit 2 ;;
esac

# In a linked worktree .git is a file that points outside the mounted checkout. gitleaks then reads
# nothing and still exits 0, so refuse instead of reporting a clean scan.
[ -d .git ] || { echo "ERROR: linked worktree, the container cannot read its Git data; scan from the main checkout" >&2; exit 2; }

# Take the image from the workflow, so the two cannot drift apart.
image=$(grep -oE 'ghcr\.io/gitleaks/gitleaks:[^ ]+' .github/workflows/ci.yml | head -n 1 || true)
[ -n "$image" ] || { echo "ERROR: no gitleaks image in ci.yml" >&2; exit 2; }

# Git Bash on Windows would rewrite /repo to a Windows path.
root=$(pwd -W 2> /dev/null || pwd)
MSYS_NO_PATHCONV=1 docker run --rm -v "$root:/repo:ro" "$image" git ${mode[@]+"${mode[@]}"} --redact --verbose /repo
