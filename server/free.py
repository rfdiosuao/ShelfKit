"""Anonymous catalog-only API. No user balances, upstream URLs or client-supplied prompts."""
import base64, hashlib, hmac, io, ipaddress, json, os, secrets, sqlite3, threading, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.request import Request, build_opener, HTTPRedirectHandler
from PIL import Image, ImageOps

KEY = Path(os.environ["CREDENTIALS_DIRECTORY"],"upstream").read_text().strip()
PROMPTS = json.loads(Path(__file__).with_name("prompts.json").read_text())
LIMITS = {"scan": (60,300), "photo": (10,50)}
SLOTS = threading.BoundedSemaphore(5)
DB = os.path.join(os.environ["STATE_DIRECTORY"],"limits.sqlite")
with sqlite3.connect(DB) as db:
    db.execute("CREATE TABLE IF NOT EXISTS usage(day INTEGER,kind TEXT,who TEXT,n INTEGER, PRIMARY KEY(day,kind,who))")

def reserve(ip, kind):
    day = (int(time.time())+28800)//86400
    addr = ipaddress.ip_address(ip)
    network = str(ipaddress.ip_network((addr,64 if addr.version==6 else 32),strict=False))
    tag = hmac.new(KEY.encode(),f"{day}:{network}".encode(),hashlib.sha256).hexdigest()
    with sqlite3.connect(DB) as db:
        db.execute("BEGIN IMMEDIATE")
        db.execute("DELETE FROM usage WHERE day<?",(day,))
        for who,limit in zip((tag,"all"), LIMITS[kind]):
            db.execute("INSERT OR IGNORE INTO usage VALUES (?,?,?,0)",(day,kind,who))
            if not db.execute("UPDATE usage SET n=n+1 WHERE day=? AND kind=? AND who=? AND n<?",(day,kind,who,limit)).rowcount:
                db.rollback()
                return False
    return True

class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self,*args):
        return None

def process(kind, picture, style):
    if kind=="scan":
        path="chat/completions"
        mime="application/json"
        parts=[{"type":"text","text":PROMPTS["scan"]},{"type":"image_url","image_url":{"url":"data:image/jpeg;base64,"+base64.b64encode(picture).decode()}}]
        body=json.dumps({"model":"gpt-6-luna","reasoning_effort":"low","max_completion_tokens":4096,"messages":[{"role":"user","content":parts}]}).encode()
    else:
        path="images/edits"
        boundary=secrets.token_hex(16)
        mime="multipart/form-data; boundary="+boundary
        fields={"model":"gpt-image-2.5-sunburst","prompt":PROMPTS[style],"size":"1024x1024","n":"1","output_format":"jpeg"}
        body=b"".join(f'--{boundary}\r\nContent-Disposition: form-data; name="{k}"\r\n\r\n{v}\r\n'.encode() for k,v in fields.items())
        body+=f'--{boundary}\r\nContent-Disposition: form-data; name="image"; filename="photo.jpg"\r\nContent-Type: image/jpeg\r\n\r\n'.encode()+picture+f'\r\n--{boundary}--\r\n'.encode()
    req=Request("http://127.0.0.1:8317/v1/"+path,data=body,headers={"Authorization":"Bearer "+KEY,"Content-Type":mime})
    with build_opener(NoRedirect).open(req,timeout=150 if kind=="scan" else 260) as response:
        r=json.loads(response.read(22000000))
    if kind=="photo":
        img=base64.b64decode(r["data"][0]["b64_json"],validate=True)
        with Image.open(io.BytesIO(img),formats=["PNG","JPEG","WEBP"]) as result:
            result.verify()
        return {"data":[{"b64_json":base64.b64encode(img).decode()}]}
    text=r["choices"][0]["message"]["content"]
    rows=json.loads(text[text.index("["):text.rindex("]")+1])
    cleaned=[]
    for row in rows[:60]:
        box=row.get("box")
        if not isinstance(box,list) or len(box)!=4 or not all(type(x) in (int,float) and 0<=x<=1000 for x in box):continue
        if box[0]>=box[2] or box[1]>=box[3]:continue
        item={k:str(row.get(k) or "")[:96] for k in ("name","color","category","style","spec","material")}
        cleaned.append(dict(item,box=box))
    return {"choices":[{"message":{"content":json.dumps(cleaned,ensure_ascii=False)}}]}

class API(BaseHTTPRequestHandler):
    def log_message(self,*args):pass
    def reply(self,code,obj=None):
        body=json.dumps(obj or {},ensure_ascii=False).encode()
        self.send_response(code)
        self.send_header("Content-Type","application/json")
        self.send_header("Cache-Control","no-store")
        self.send_header("Content-Length",str(len(body)))
        self.end_headers()
        self.wfile.write(body)
    def do_POST(self):
        kind=self.path.split("/")[-1]
        if kind not in LIMITS:return self.reply(404)
        if not SLOTS.acquire(False):return self.reply(503)
        try:
            try:
                self.connection.settimeout(20)
                length=int(self.headers.get("Content-Length",0))
                if not 0<length<=6000000:return self.reply(413)
                style=self.headers.get("X-Style","styledOther")
                if style not in ("truePhoto","styledBag","styledOther"):return self.reply(400)
                with Image.open(io.BytesIO(self.rfile.read(length)),formats=["JPEG","PNG","WEBP"]) as src:
                    if src.width*src.height>6000000 or min(src.size)<24:return self.reply(400)
                    src=ImageOps.exif_transpose(src).convert("RGB")
                    src.thumbnail((1800,1800))
                    out=io.BytesIO()
                    src.save(out,format="JPEG",quality=92)
                ip=str(ipaddress.ip_address(self.headers["X-Real-IP"]))
            except Exception:return self.reply(400)
            if not reserve(ip,kind):return self.reply(429)
            try:result=process(kind,out.getvalue(),style)
            except Exception:return self.reply(502)
            self.reply(200,result)
        finally:SLOTS.release()

if __name__=="__main__":
    ThreadingHTTPServer(("127.0.0.1",18462),API).serve_forever()
