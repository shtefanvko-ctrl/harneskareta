"""Targeted regression for the physical 0.79 crash. Source order gate, not device launch."""
import pathlib,re,sys
p=pathlib.Path(sys.argv[1] if len(sys.argv)>1 else "android/app/MainActivity.java")
s=p.read_text()
def body(name):
    hit=re.search(r"\b"+re.escape(name)+r"\s*\([^;{}]*\)\s*\{",s)
    if not hit:raise AssertionError("missing "+name)
    # Found declarations are unambiguous in MainActivity; count nested braces.
    start=hit.end();level=1
    for i in range(start,len(s)):
        if s[i]=="{":level+=1
        elif s[i]=="}":
            level-=1
            if level==0:return s[start:i]
    raise AssertionError("unbalanced "+name)
on=body("onCreate")
hermes=body("renderHermes")
# Physical log: renderHermes called before diagnostics = new LinearLayout and add(diagnostics, labReceipt) crashed.
if re.search(r"\bdiagnostics\b|\blabReceipt\b",hermes):raise AssertionError("early home renderer must not touch later diagnostics container")
init=on.index("diagnostics = new LinearLayout(this)")
call=on.index("renderLabReceipt(diagnostics)")
set_content=on.index("setContentView(screen)")
assert init<call<set_content and on.count("renderLabReceipt(diagnostics)")==1
receipt=body("renderLabReceipt")
assert "labReceipt = new LinearLayout(this)" in receipt and "labReceiptStatus = label" in receipt
assert receipt.index("labReceipt.setVisibility(View.GONE)")<receipt.index("add(parent, labReceipt, 8)")
assert "add(diagnostics" not in receipt
print("MainActivity startup order PASS (source regression; not physical launch)")
