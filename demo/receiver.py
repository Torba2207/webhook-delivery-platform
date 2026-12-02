"""Demo webhook receiver: fails the first attempt of every event and accepts the next one."""

from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

seen = set()


class Receiver(BaseHTTPRequestHandler):
    def do_POST(self):
        body = self.rfile.read(int(self.headers["Content-Length"])).decode()
        webhook_id = self.headers["webhook-id"]
        status = 200 if webhook_id in seen else 500
        seen.add(webhook_id)
        print(f"{status} webhook-id={webhook_id} signature={self.headers['webhook-signature']} {body}", flush=True)
        self.send_response(status)
        self.end_headers()

    def log_message(self, *args):
        pass


ThreadingHTTPServer(("", 8000), Receiver).serve_forever()
