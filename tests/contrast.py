"""Check foreground and background pairs used by Kutlo's custom views."""
def luminance(rgb):
    def linear(channel):
        v = channel / 255
        return v/12.92 if v <= .04045 else ((v+.055)/1.055)**2.4
    return sum(k*linear(v) for k,v in zip((.2126,.7152,.0722),bytes.fromhex(rgb)))

def check(fg,bg,limit):
    dark,light = sorted((luminance(fg),luminance(bg)))
    ratio = (light+.05)/(dark+.05)
    print(f"{fg} on {bg}: {ratio:.2f}")
    assert ratio >= limit

for bg in ("121315","222326"):
    for fg in ("f5f5f3","b1b5bc","78e4c0","ffb58e"):
        check(fg,bg,4.5)
for fill in ("78e4c0","8dbbb0","aaa4bd","d2c1f5","9bc6ef"):
    check("121315",fill,4.5)
    check(fill,"222326",3)
