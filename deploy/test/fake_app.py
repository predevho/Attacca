"""배포 시험에 쓰는 가짜 앱. BEHAVIOR에 따라 켜지지 않거나, 바뀐 뒤 오류를 낸다."""
import os
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

BEHAVIOR = os.environ["BEHAVIOR"]
VERSION = os.environ["VERSION"]
started = time.time()

if BEHAVIOR == "crash":
    sys.exit(1)
# 특수문자가 든 설정값이 그대로 전달되는지 본다.
if os.environ["DB_PASSWORD"] != "p$HOME='a\"b #c":
    sys.exit("설정값이 바뀌었다")


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        status, body = 200, VERSION
        if self.path == "/actuator/health":
            sick = BEHAVIOR == "unhealthy" or os.path.exists("/tmp/sick") or (
                BEHAVIOR == "dies-later" and time.time() - started > 12)
            status = 503 if sick else 200
        elif self.path == "/actuator/prometheus":
            errors = 50 if BEHAVIOR == "errors-later" and time.time() - started > 12 else 0
            body = (
                'http_server_requests_seconds_count{method="GET",status="200",uri="/a"} 7\n'
                f'http_server_requests_seconds_count{{method="GET",status="500",uri="/a"}} {errors}\n')
        elif BEHAVIOR == "broken-api" and "performances" in self.path:
            status = 500
        self.send_response(status)
        self.end_headers()
        self.wfile.write(body.encode())

    def log_message(self, *args):
        pass


management = ThreadingHTTPServer(("", 9000), Handler)
threading.Thread(target=management.serve_forever, daemon=True).start()
ThreadingHTTPServer(("", 8080), Handler).serve_forever()
