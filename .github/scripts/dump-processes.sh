#!/bin/sh
# Records what is running, for a CI check that hangs: every process, the threads of each JVM (the
# Gradle and Kotlin daemons, workers, test workers) and the end of each Gradle daemon's log, into
# build/reports/processes/NAME, which the reports upload takes along. Never fails.
#
# jcmd attaches to each JVM at once, each for at most 30 seconds, and its dump needs the JVM to
# reach a safepoint. A JVM it cannot attach to gets SIGQUIT, which has HotSpot print the same dump
# to the JVM's own output. That also needs a safepoint, so it helps only where attaching failed,
# and its output is in a file here only for the Gradle daemon, whose output is its log.
#
# Usage: .github/scripts/dump-processes.sh NAME [PID...]   (default: every java process of ours)
set -u

out=build/reports/processes/$1
shift
mkdir -p "$out"
ps -eo pid,ppid,etime,args --forest > "$out/ps.txt" 2>&1

if [ $# -eq 0 ]; then
    # One word per process id.
    # shellcheck disable=SC2046
    set -- $(pgrep -u "$(id -u)" -x java)
fi

for pid in "$@"; do
    (
        timeout 30 jcmd "$pid" Thread.print > "$out/threads-$pid.txt" 2>&1 ||
            : > "$out/threads-$pid.failed"
    ) &
done
wait

quit=0
for pid in "$@"; do
    if [ -e "$out/threads-$pid.failed" ] && kill -QUIT "$pid" 2> /dev/null; then
        quit=1
    fi
done
# Time for the JVMs to print it.
if [ "$quit" -eq 1 ]; then
    sleep 5
fi

# Daemon logs are at DEBUG level and large: the end has what was running.
for log in "${GRADLE_USER_HOME:-$HOME/.gradle}"/daemon/*/*.out.log; do
    if [ -f "$log" ]; then
        version=$(basename "$(dirname "$log")")
        tail -n 2000 "$log" > "$out/daemon-$version-$(basename "$log")"
    fi
done
exit 0
