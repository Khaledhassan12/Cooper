#!/usr/bin/env python3
"""Run the exact production timing predicate and its regression cases on JDK 21.

The phone flavor uses AGP 9's configuration, where the traditional
testStmobileReleaseUnitTest task is not registered. These tests are pure Java:
extract the timing method and constants from AppUpdates without loading Android
classes, then run the checked-in regression cases using Java source-file mode.
"""
import pathlib
import re
import subprocess
import tempfile

ROOT = pathlib.Path(__file__).resolve().parent.parent
SOURCE = ROOT / "mobile/src/stmobile/java/banzema/productions/cooper/update/AppUpdates.java"
TESTS = ROOT / "mobile/src/test/java/banzema/productions/cooper/update/AutoUpdateCheckTest.java"


def require_match(pattern, text):
    match = re.search(pattern, text, re.MULTILINE | re.DOTALL)
    if match is None:
        raise RuntimeError(f"Could not locate timing policy or tests: {pattern}")
    return match.group(0)


def main():
    source = SOURCE.read_text(encoding="utf-8")
    names = ("AUTO_CHECK_MS", "FOREGROUND_CHECK_MS", "AUTO_RETRY_MS", "AUTO_JOIN_MS")
    constants = "\n".join(
        require_match(r"^    private static final long " + key + r" = [^;]+;", source)
        for key in names
    )
    method = require_match(r"^    static boolean isAutoCheckDue\(.*?^    \}", source)

    tests = TESTS.read_text(encoding="utf-8")
    cases = re.findall(r"@Test\s+public void (\w+)\(\)", tests)
    if not cases:
        raise RuntimeError("No timing regression cases found")
    test_class = tests[tests.index("public class AutoUpdateCheckTest"):].strip()
    test_class = test_class.replace("public class AutoUpdateCheckTest", "class AutoUpdateCheckTest", 1)
    test_class = re.sub(r"@Test\s+", "", test_class)
    if not test_class.endswith("}"):
        raise RuntimeError("Unexpected test class format")
    test_class = test_class[:-1] + """
    private static void assertTrue(boolean value) {
        if (!value) throw new AssertionError("expected true");
    }
    private static void assertFalse(boolean value) {
        if (value) throw new AssertionError("expected false");
    }
}
"""
    calls = "\n".join(f"        tests.{name}();" for name in cases)
    runner = (
        "class AutoUpdatePolicyRunner {\n"
        "    public static void main(String[] args) {\n"
        "        AutoUpdateCheckTest tests = new AutoUpdateCheckTest();\n"
        + calls + "\n"
        + f'        System.out.println("{len(cases)} timing-policy regression tests passed");\n'
        + "    }\n}\n"
        + "class AppUpdates {\n" + constants + "\n" + method + "\n}\n"
        + test_class
    )

    with tempfile.TemporaryDirectory() as temp:
        path = pathlib.Path(temp) / "AutoUpdatePolicyRunner.java"
        path.write_text(runner, encoding="utf-8")
        subprocess.run(["java", str(path)], check=True)


if __name__ == "__main__":
    main()
