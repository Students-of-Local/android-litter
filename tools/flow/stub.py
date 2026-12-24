import json, sys, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

MODELS = ["stub-1", "stub-2"]
ANSWERS = {"product of 127 and 43": "5461", "sum of 1000 and 234": "1234", "product of 111 and 7": "777"}


def text_of(message):
    content = message.get("content") or ""
    return content if isinstance(content, str) else " ".join(part.get("text", "") for part in content)


class Stub(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"

    def log_message(self, *_):
        pass

    def do_GET(self):
        body = json.dumps({"object": "list", "data": [{"id": m, "object": "model", "owned_by": "stub", "context_length": 32768} for m in MODELS]}).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)

    def do_POST(self):
        request = json.loads(self.rfile.read(int(self.headers["Content-Length"])))
        messages = request["messages"]
        users = [text_of(m) for m in messages if m["role"] == "user"]
        asked = users[-1] if users else ""
        tools = {t["function"]["name"]: t["function"].get("parameters", {}) for t in request.get("tools", [])}
        print(json.dumps({"at": time.time(), "asked": asked[-200:], "last": messages[-1]["role"], "tools": sorted(tools)}), flush=True)
        self.send_response(200)
        self.send_header("Content-Type", "text/event-stream")
        self.send_header("Connection", "close")
        self.end_headers()

        def send(delta, finish=None, usage=None):
            chunk = {"id": "stub", "object": "chat.completion.chunk", "model": request["model"], "choices": [{"index": 0, "delta": delta, "finish_reason": finish}]}
            if usage:
                chunk["usage"] = usage
            self.wfile.write(b"data: " + json.dumps(chunk).encode() + b"\n\n")
            self.wfile.flush()

        usage = {"prompt_tokens": 1000, "completion_tokens": 50, "total_tokens": 1050}
        send({"role": "assistant"})
        if "make a file" in asked and messages[-1]["role"] == "user" and "bash" in tools:
            field = (tools["bash"].get("required") or ["script"])[0]
            send({"tool_calls": [{"index": 0, "id": "call_1", "type": "function", "function": {"name": "bash", "arguments": json.dumps({field: "echo made on the computer > made.txt"})}}]})
            send({}, "tool_calls", usage)
        else:
            slow = "count slowly" in asked
            judged = "<condition>" in asked
            words = ["PASS"] if judged else ["Phone", "check"] if not tools else [f"tick{n}" + ("\n\n" if n % 6 == 0 else "") for n in range(1, 61)] + ["counted"] if slow else next(([answer] for question, answer in ANSWERS.items() if question in asked), "This is **the** answer from the computer.".split())
            for word in words:
                send({"content": word + " "})
                time.sleep(0.25 if slow else 0.03)
            send({}, "stop", usage)
        self.wfile.write(b"data: [DONE]\n\n")
        self.close_connection = True


class Server(ThreadingHTTPServer):
    def handle_error(self, *_):
        pass


Server(("127.0.0.1", int(sys.argv[1])), Stub).serve_forever()
