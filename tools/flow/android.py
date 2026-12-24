import json, os, re, subprocess, sys, time
import xml.etree.ElementTree as ET

root, host, eukhe, out = sys.argv[1:5]
port = "18777"
here = os.path.dirname(os.path.abspath(__file__))
app = "com.sigkitten.litter.android"
os.makedirs(out, exist_ok=True)
results = []
desk = []
serving = None


def adb(*args, check=False, raw=False):
    done = subprocess.run(["adb", *args], capture_output=True, timeout=60)
    if check and done.returncode:
        raise RuntimeError(done.stderr.decode()[:300])
    return done.stdout if raw else done.stdout.decode(errors="replace")


def shell(line):
    return adb("shell", line)


def screen():
    text = adb("exec-out", "uiautomator", "dump", "/dev/tty")
    end = text.rfind("</hierarchy>")
    if end < 0:
        return []
    nodes = []
    for node in ET.fromstring(text[text.index("<hierarchy"):end + 12]).iter("node"):
        a, b, c, d = map(int, re.findall(r"-?\d+", node.get("bounds")))
        nodes.append({"text": node.get("text") or "", "desc": node.get("content-desc") or "", "at": ((a + c) // 2, (b + d) // 2), "enabled": node.get("enabled") == "true"})
    return nodes


def words(nodes):
    return [n["text"] or n["desc"] for n in nodes if n["text"] or n["desc"]]


def look(pattern, nodes):
    return next((n for n in nodes if re.search(pattern, n["text"]) or re.search(pattern, n["desc"])), None)


def wait(pattern, limit=20, gone=False):
    start = time.monotonic()
    nodes = []
    while time.monotonic() - start < limit:
        nodes = screen()
        if nodes and bool(look(pattern, nodes)) != gone:
            return look(pattern, nodes) or True, time.monotonic() - start
    raise AssertionError(f"{'still there' if gone else 'never shown'} after {limit} s: {pattern}; the screen has {words(nodes)}")


def tap(pattern, limit=20):
    node, _ = wait(pattern, limit)
    shell(f"input tap {node['at'][0]} {node['at'][1]}")
    time.sleep(0.4)


def type_text(text):
    tap("^Message$")
    time.sleep(1)
    shell("input text '" + text.replace(" ", "%s") + "'")
    wait(re.escape(text))


def thread():
    shell("cmd connectivity airplane-mode disable")
    for _ in range(4):
        nodes = screen()
        if look("^Message$", nodes):
            return
        if look("^Threads$", nodes):
            tap("Phone check")
            wait("^Message$")
            return
        if look("^Gallery$|^Messaging$", nodes):
            shell(f"am start -n {app}/ai.localstudio.litter.MainActivity")
        else:
            shell("input keyevent BACK")
        time.sleep(1)
    raise AssertionError(f"no way back to the thread from {words(screen())}")


def step(name, inside=True):
    def run(body):
        number = len(results) + 1
        try:
            if inside:
                thread()
            note = body() or ""
            results.append((True, name))
            print(f"PASS {number} {name} {note}", flush=True)
        except Exception as error:
            results.append((False, name))
            print(f"FAIL {number} {name}: {type(error).__name__} {str(error)[:1500]}", flush=True)
        with open(f"{out}/{number:02}.png", "wb") as file:
            file.write(adb("exec-out", "screencap", "-p", raw=True))
    return run


def environment():
    return {k: v for k, v in os.environ.items() if not k.startswith("EUKHE")} | {"EUKHE_BIN": eukhe}


def serve(*more):
    global serving
    log = open(f"{out}/host.log", "a")
    serving = subprocess.Popen(["bash", f"{here}/host.sh", root, port, host, "--project", f"{root}/demo", *more], stdout=log, stderr=log, env=environment())


def client(*args):
    done = subprocess.run(["bash", f"{here}/host.sh", root, port, eukhe, *args], capture_output=True, env=environment(), timeout=60)
    return done.stdout.decode() + done.stderr.decode()


def asked(text):
    lines = [json.loads(line) for line in open(f"{out}/stub.log") if line.startswith("{") and line.endswith("}\n")]
    return sum(line["asked"].strip().endswith(text) and line["last"] == "user" and bool(line["tools"]) for line in lines)


def picture(name):
    with open(f"{out}/{name}.png", "wb") as file:
        file.write(adb("exec-out", "screencap", "-p", raw=True))


def catch_up(text, limit=60):
    start = time.monotonic()
    while asked(text) == 0:
        assert time.monotonic() - start < limit, f"never delivered: {text}"
        time.sleep(0.1)
    return time.monotonic() - start


stub = subprocess.Popen([sys.executable, f"{here}/stub.py", port], stdout=open(f"{out}/stub.log", "w"), stderr=subprocess.STDOUT)
serve("--pair")
link = None
for _ in range(120):
    time.sleep(0.5)
    found = re.search(r"^localstudio://\S+", open(f"{out}/host.log").read(), re.M)
    if found and "connected to the Eukhe daemon" in open(f"{out}/host.log").read():
        link = found[0]
        break
print("link", bool(link), flush=True)
for grant in ("POST_NOTIFICATIONS", "CAMERA"):
    shell(f"pm grant {app} android.permission.{grant}")
adb("logcat", "-c")


@step("the first start shows the pair screen", inside=False)
def _():
    print(shell(f"am start -W -n {app}/ai.localstudio.litter.MainActivity"))
    return f"{wait('Paste Link', 60)[1]:.1f} s"


@step("a link from outside waits for a tap, then pairs and opens the list", inside=False)
def _():
    shell(f"am start -a android.intent.action.VIEW -d '{link}'")
    wait("A link asked to pair this phone")
    picture("02-offer")
    buttons = [n for n in screen() if n["text"] == "Pair"]
    start = time.monotonic()
    shell(f"input tap {buttons[-1]['at'][0]} {buttons[-1]['at'][1]}")
    wait("^Threads$")
    wait("No threads yet")
    return f"{time.monotonic() - start:.1f} s"


@step("a new thread in the project gets its answer", inside=False)
def _():
    tap("^New thread$")
    tap("^Project$|^No project$")
    tap("^demo$")
    type_text("hello from the phone")
    start = time.monotonic()
    tap("^Send$")
    wait("is the answer from the computer", 60)
    assert asked("hello from the phone") == 1, asked("hello from the phone")
    return f"{time.monotonic() - start:.1f} s"


@step("the same thread continues, runs a tool on the computer and shows it")
def _():
    type_text("please make a file")
    tap("^Send$")
    tap("^Ran 1 command$", 60)
    wait("made.txt", 20)
    assert open(f"{root}/demo/made.txt").read() == "made on the computer\n"


@step("the changes of that turn open and name the file")
def _():
    tap("^Changes$")
    tap("^made.txt$")
    picture("diff")
    wait("made on the computer", 20)


@step("a message sent on the computer shows up on the phone")
def _():
    listed = client("list")
    print(listed)
    desk.append(re.search(r"\b[0-9a-f]{12}\b", listed)[0])
    start = time.monotonic()
    print(client("send", desk[0], "typed at the desk"))
    wait("typed at the desk", 30)
    return f"{time.monotonic() - start:.1f} s"


@step("the network goes away while the computer answers, and the rest arrives by itself")
def _():
    wait("^Stop$", 30, gone=True)
    type_text("count slowly please")
    tap("^Send$")
    time.sleep(4)
    picture("streaming-1")
    time.sleep(1)
    picture("streaming-2")
    print("shown while it was still counting:", [w for w in words(screen()) if "tick" in w][:3], asked("count slowly please"))
    shell("cmd connectivity airplane-mode enable")
    time.sleep(20)
    seen = " ".join(words(screen()))
    assert "counted" not in seen, "the phone was still connected"
    shell("cmd connectivity airplane-mode disable")
    start = time.monotonic()
    wait("counted", 60)
    assert asked("count slowly please") == 1, asked("count slowly please")
    return f"{time.monotonic() - start:.1f} s after the network was allowed again"


@step("a message sent with no network waits, and is delivered once")
def _():
    shell("cmd connectivity airplane-mode enable")
    time.sleep(3)
    type_text("sent from a tunnel")
    tap("^Send$")
    time.sleep(5)
    assert asked("sent from a tunnel") == 0
    print(words(screen()))
    shell("cmd connectivity airplane-mode disable")
    took = catch_up("sent from a tunnel")
    time.sleep(8)
    assert asked("sent from a tunnel") == 1, asked("sent from a tunnel")
    return f"{took:.1f} s"


@step("Stop on the phone ends the run on the computer")
def _():
    type_text("count slowly again")
    tap("^Send$")
    time.sleep(3)
    shell("input keyevent BACK")
    start = time.monotonic()
    tap("^Stop$", 12)
    while "working" in client("list"):
        assert time.monotonic() - start < 20, "still running"
    took = time.monotonic() - start
    wait("^Stop$", 20, gone=True)
    assert "counted" not in words(screen())[-1]
    return f"{took:.1f} s"


@step("an answer that finishes while the phone is in the background is there on return")
def _():
    type_text("count slowly while away")
    tap("^Send$")
    catch_up("count slowly while away")
    shell("input keyevent HOME")
    time.sleep(22)
    posted = shell("dumpsys notification --noredact")
    print("notification while in the background:", re.findall(r"android\.(?:title|text)=String \(([^)]*)\)", posted[posted.find("NotificationRecord"):])[:6])
    time.sleep(40)
    shell(f"am start -n {app}/ai.localstudio.litter.MainActivity")
    start = time.monotonic()
    while True:
        seen = " ".join(words(screen()))
        if "counted" in seen and "Operation aborted" not in seen:
            break
        assert time.monotonic() - start < 30, seen
    assert asked("count slowly while away") == 1
    return f"{time.monotonic() - start:.1f} s"


@step("search finds the thread by a word inside it")
def _():
    shell("input keyevent BACK")
    if look("^Threads$", screen()) is None:
        shell("input keyevent BACK")
    tap("^Search$")
    time.sleep(1)
    shell("input text tunnel")
    wait("Phone check", 20)
    tap("Phone check")
    wait("sent from a tunnel", 20)


@step("with the computer off, a killed app starts again and still shows the thread")
def _():
    serving.terminate()
    serving.wait(20)
    shell(f"am force-stop {app}")
    time.sleep(1)
    print(shell(f"am start -W -n {app}/ai.localstudio.litter.MainActivity"))
    wait("^Threads$", 30)
    tap("Phone check")
    wait("counted", 20)
    wait("unreachable|Connecting to", 40)


@step("the computer comes back, and the phone continues without being touched", inside=False)
def _():
    serve()
    start = time.monotonic()
    wait("unreachable|Connecting to|is starting", 60, gone=True)
    took = time.monotonic() - start
    type_text("still here")
    tap("^Send$")
    return f"{took:.1f} s, then delivered in {catch_up('still here'):.1f} s"


@step("the app never crashed or froze", inside=False)
def _():
    log = adb("logcat", "-d")
    open(f"{out}/logcat.txt", "w").write(log)
    bad = [line for line in log.splitlines() if re.search(r"FATAL EXCEPTION|Fatal signal|ANR in " + app, line)]
    assert not bad, bad[:5]
    return " ".join(re.findall(r"(?:Janky frames|50th percentile|99th percentile)[^\n]*", shell(f"dumpsys gfxinfo {app}"))[:3])


serving.terminate()
stub.terminate()
print(f"{sum(ok for ok, _ in results)} of {len(results)} passed")
sys.exit(any(not ok for ok, _ in results))
