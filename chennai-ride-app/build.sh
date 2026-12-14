#!/usr/bin/env bash
set -euo pipefail
mkdir -p out
find src -name "*.java" > sources.txt
javac --release 17 -encoding UTF-8 -d out @sources.txt
rm -f sources.txt
java -cp out com.ridehailing.check.SelfCheck
java -cp out com.ridehailing.app.ChennaiRideApp
