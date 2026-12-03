#!/bin/sh
# Runs Maven and tries again when a download fails (Maven Central sometimes answers "429 Too Many Requests"
# to the shared build servers of GitHub). Tries 1 and 2 use Maven Central, tries 3 to 5 use a Google-hosted
# mirror of Maven Central, with a longer wait between tries.
# Usage: sh mvn-retry.sh <mvn or ./mvnw> <maven arguments>
DIR="$(cd "$(dirname "$0")" && pwd)"
CMD="$1"; shift
run_mvn() {
  case "$CMD" in
    *mvnw) sh "$CMD" "$@" ;;
    *) "$CMD" "$@" ;;
  esac
}
i=1
while [ "$i" -le 5 ]; do
  if [ "$i" -ge 3 ]; then
    echo "Maven, try $i of 5 (through the mirror)"
    run_mvn -s "$DIR/maven-mirror-settings.xml" "$@" && exit 0
  else
    echo "Maven, try $i of 5"
    run_mvn "$@" && exit 0
  fi
  echo "Maven failed (try $i of 5). Waiting $((i * 20)) seconds before the next try."
  sleep $((i * 20))
  i=$((i + 1))
done
echo "Maven failed 5 times." >&2
exit 1
