#!/bin/sh
set -e
out=$(mktemp -d)
javac -d "$out" src/main/java/io/github/jetneko33/flyingswords/SwordMath.java test/SwordMathTest.java
java -cp "$out" SwordMathTest
