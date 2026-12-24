"""Fa girare le prove sul PC e dice in breve quali non passano. Esempio: python tools/prove.py '*PagesTest*'"""
import glob
import os
import subprocess
import sys
import time
import xml.etree.ElementTree as xml

sys.stdout.reconfigure(encoding="utf-8")
os.environ.setdefault("JAVA_HOME", r"C:\Program Files\Android\Android Studio\jbr")
names = [part for name in sys.argv[1:] for part in ("--tests", name)]
start = time.time()
run = subprocess.run(
    [os.path.abspath("gradlew.bat"), "-q", ":app:testDebugUnitTest", "--rerun", *names],
    capture_output=True, text=True, encoding="utf-8", errors="replace",
)
passed, failed = 0, []
for path in glob.glob("app/build/test-results/testDebugUnitTest/*.xml"):
    # Se la compilazione si ferma, lì ci sono ancora i risultati di prima.
    if os.path.getmtime(path) < start:
        continue
    for case in xml.parse(path).getroot().iter("testcase"):
        problem = case.find("failure")
        if problem is None:
            passed += case.find("skipped") is None
        else:
            failed.append((case, problem))
for case, problem in failed:
    print(f"✗ {case.get('classname').split('.')[-1]}: {case.get('name')}")
    lines = (problem.text or "").splitlines()
    print("   ", (problem.get("message") or "")[:1500])
    print("   ", next((line.strip() for line in lines if "voltapagina" in line and line.strip().startswith("at ")), ""))
print(f"{passed} passate, {len(failed)} no")
if run.returncode and not failed:
    print("\n".join(line for line in (run.stdout + run.stderr).splitlines() if line.startswith("e: ")) or run.stderr[-1500:])
