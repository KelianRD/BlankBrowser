"""Exercise the assembled HubRequest against an ephemeral loopback HTTPS provider."""
import http.server
import json
import os
from pathlib import Path
import ssl
import subprocess
import tempfile
import threading
import time

# Only the Android clock needs a host implementation. Use the actual compiled
# request, provider and policy classes and a trust store local to the test JVM.
client = r"""
import org.mozilla.fenix.hub.*;
import kotlin.Unit;
import kotlinx.coroutines.BuildersKt;
import kotlin.coroutines.EmptyCoroutineContext;
import java.util.ArrayList;
public class Probe {
    static String run(String url, boolean cancel) throws Exception {
        HubRequest call = new HubRequest();
        if (cancel) call.abort();
        var output = new ArrayList<String>();
        BuildersKt.<Unit>runBlocking(EmptyCoroutineContext.INSTANCE, (scope, continuation) ->
            call.stream(new Provider("Custom", url, "fixture"), "", "synthetic prompt",
                (chunk, c) -> {output.add(chunk); return Unit.INSTANCE;}, continuation));
        if (!output.contains("First") || !output.getLast().equals("First second"))
            throw new AssertionError(output);
        return output.getLast();
    }
    public static void main(String[] args) throws Exception {
        run(args[0]+"/stream",false);
        for (String path : new String[]{"/limited","/redirect"}) {
            try {run(args[0]+path,false); throw new AssertionError(path);}
            catch (HubError e) {
                String expected = path.equals("/limited") ? "Rate limit" : "Redirect blocked";
                if (!e.getMessage().contains(expected)) throw e;
            }
        }
        try {run(args[0]+"/cancelled",true); throw new AssertionError();}
        catch (java.util.concurrent.CancellationException expected) {}
    }
}
"""

class Handler(http.server.BaseHTTPRequestHandler):
    def do_POST(self):
        received.append(self.path)
        body = json.loads(self.rfile.read(int(self.headers['Content-Length'])))
        assert self.headers.get("Cookie") is None
        assert body["stream"] and body["model"] == "fixture"
        assert body["messages"][-1] == {"role":"user","content":"synthetic prompt"}
        self.send_response({"/stream":200,"/limited":429,"/redirect":307}[self.path])
        self.send_header("Content-Type","text/event-stream")
        if self.path == "/redirect":
            self.send_header("Location","/cancelled")
        self.end_headers()
        if self.path == "/stream":
            for text in ["First"," second"]:
                data = {"choices":[{"delta":{"content":text}}]}
                self.wfile.write(("data: "+json.dumps(data)+"\n\n").encode())
                self.wfile.flush()
                time.sleep(.12)
            self.wfile.write(b"data: [DONE]\n\n")

def run(*args):
    subprocess.run(args,cwd=tmp,check=True)

base = Path("/workspace/android/firefox-162.0/obj-android/gradle/build/mobile/android/fenix/app")
cache = Path(os.environ["GRADLE_USER_HOME"])/"caches/modules-2/files-2.1"
jars = [next(cache.rglob(name)) for name in
        ("kotlin-stdlib-2.4.21.jar","kotlinx-coroutines-core-jvm-1.11.0.jar","json-20260814.jar")]
cp = os.pathsep.join(map(str,[".",base/"intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes",
                              *jars, Path(os.environ["ANDROID_HOME"])/"platforms/android-37/android.jar"]))
with tempfile.TemporaryDirectory() as tmp:
    files = Path(tmp)
    (files/"Probe.java").write_text(client)
    (files/"SystemClock.java").write_text("package android.os; public class SystemClock {public static long elapsedRealtime(){return System.nanoTime()/1000000;}}")
    run("javac","-proc:none","-cp",cp,"-d",".","SystemClock.java","Probe.java")
    run("openssl","req","-new","-x509","-noenc","-newkey","ec","-pkeyopt","ec_paramgen_curve:prime256v1",
        "-keyout","key.pem","-out","cert.pem","-days","1","-subj","/CN=localhost","-addext","subjectAltName=IP:127.0.0.1")
    run("keytool","-importcert","-file","cert.pem","-keystore","fixture.p12","-storepass","changeit","-noprompt")
    received = []
    with http.server.HTTPServer(("127.0.0.1",0),Handler) as server:
        tls = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        tls.load_cert_chain(files/"cert.pem",files/"key.pem")
        server.socket = tls.wrap_socket(server.socket,server_side=True)
        threading.Thread(target=server.serve_forever,daemon=True).start()
        try:
            run("java","-cp",cp,"-Djavax.net.ssl.trustStore=fixture.p12","-Djavax.net.ssl.trustStorePassword=changeit",
                "Probe",f"https://127.0.0.1:{server.server_port}")
        finally:
            server.shutdown()
        assert received == ["/stream","/limited","/redirect"]
print("Hub HTTPS streaming, 429, redirect refusal and pre-send cancellation passed.")
