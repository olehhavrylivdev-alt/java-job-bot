#!/bin/bash
# The one check that decides whether a change is good. CI and the Claude Code Stop hook both run it.
# Works from a fresh clone on Ubuntu with JDK 21 and Docker. Exits non-zero if anything fails.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")/.."

echo "== Private files stay out of Git"
# The repository is public. The secret scan finds keys and tokens, not personal documents.
for path in .env profile.yaml profile.yml profile.local.yml cv.pdf CV.PDF cv.doc cv.docx data/vacancies.json core-service/src/test/resources/data/vacancies.json; do
  git check-ignore --quiet --no-index "$path" || { echo "ERROR: $path is not ignored"; exit 1; }
done
# `git add -f` gets past the ignore rules, so look at what is really tracked.
tracked=$(git ls-files --cached --ignored --exclude-per-directory=.gitignore)
[ -z "$tracked" ] || { printf 'ERROR: ignored files are tracked:\n%s\n' "$tracked"; exit 1; }

echo "== Docker"
# Testcontainers needs a running daemon. A cloud session has Docker installed but not started.
if ! docker info > /dev/null 2>&1; then
  if [ "$(id -u)" = 0 ] && command -v dockerd > /dev/null; then
    nohup dockerd > /tmp/dockerd.log 2>&1 < /dev/null &
    for _ in {1..30}; do docker info > /dev/null 2>&1 && break; sleep 1; done
  fi
  docker info > /dev/null 2>&1 || { echo "ERROR: Docker is not running"; exit 1; }
fi

echo "== Build and tests"
# -T 1C builds the independent modules in parallel; every test still runs.
# Reports of an earlier run would blame tests that are fixed or gone.
rm -rf -- */target/surefire-reports
./mvnw --batch-mode -T 1C clean verify || {
  # The modules log in parallel, so repeat the failures at the end, where the Stop hook reads them.
  echo "== Failed tests (if none are listed, the errors above say why)"
  grep -h -A 3 -E "<<< (FAILURE|ERROR)!" */target/surefire-reports/*.txt 2> /dev/null | head -n 40 || true
  exit 1
}
