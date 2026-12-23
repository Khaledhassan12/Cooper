#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cat > "$tmp/HomeKeywordRulesTest.java" <<'JAVA'
import banzema.productions.cooper.ui.common.HomeKeywordRules;

public final class HomeKeywordRulesTest {
    static int checks;
    static void check(boolean ok) {
        checks++;
        if (!ok) throw new AssertionError("keyword rule check " + checks);
    }
    public static void main(String[] args) {
        HomeKeywordRules empty = new HomeKeywordRules(" ,\r\n, ");
        check(empty.isEmpty());
        check(!empty.matches("any title"));
        check(new HomeKeywordRules(null).isEmpty());
        HomeKeywordRules rules = new HomeKeywordRules(" Spoiler, prank\nCHANNEL NAME\r\nspoiler ");
        check(rules.size() == 3);
        check(rules.matches("Big SPOILER today", "Other"));
        check(rules.matches(null, "My Channel Name"));
        check(!rules.matches("Cooking video", "Chef"));
        check(!rules.matches("Channel", "Name"));
        check(!rules.matches((String[]) null));
        check(new HomeKeywordRules("a+b").matches("literal a+b"));
        check(!new HomeKeywordRules("a+b").matches("aaab"));
        check(new HomeKeywordRules("カフェ").matches("ｶﾌｪ"));
        check(new HomeKeywordRules("हिंदी").matches("हिंदी गाना"));
        check(new HomeKeywordRules("café").matches("cafe\u0301"));
        System.out.println(checks + " Home keyword checks passed");
    }
}
JAVA
if command -v javac >/dev/null; then
    javac -d "$tmp" mobile/src/stmobile/java/banzema/productions/cooper/ui/common/HomeKeywordRules.java "$tmp/HomeKeywordRulesTest.java"
else
    java -m jdk.compiler/com.sun.tools.javac.Main -d "$tmp" mobile/src/stmobile/java/banzema/productions/cooper/ui/common/HomeKeywordRules.java "$tmp/HomeKeywordRulesTest.java"
fi
java -cp "$tmp" HomeKeywordRulesTest
