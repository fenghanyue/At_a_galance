"""Generate launcher layouts for each shadow and font weight."""
from pathlib import Path
import sys
import xml.etree.ElementTree as ET

layout_dir = Path(sys.argv[1]) / "layout"
template = (layout_dir / "glance.xml").read_text(encoding="utf-8")
ns = "{http://schemas.android.com/apk/res/android}"
assert template.count('android:shadowColor="#99000000"') == 2
assert template.count('android:textFontWeight="700"') == 2
for step in range(21):
    for weight in range(300, 901, 100):
        if (step, weight) == (12, 700):
            continue
        tree = ET.fromstring(template)
        assert tree.tag == "LinearLayout" and len(tree) == 2 and len(tree[1]) == 2
        alpha = (step * 255 + 10) // 20
        family = {300: "sans-serif-light", 500: "sans-serif-medium",
                  800: "sans-serif-black", 900: "sans-serif-black"}.get(weight, "sans-serif")
        for t in (tree[0], tree[1][1]):
            t.set(ns + "shadowColor", f"#{alpha:02X}000000")
            t.set(ns + "fontFamily", family)
            t.set(ns + "textStyle", "bold" if weight in (600, 700) else "normal")
            t.set(ns + "textFontWeight", str(weight))
        ET.register_namespace("android", ns.strip("{}"))
        ET.ElementTree(tree).write(layout_dir / f"glance_style_{step}_{weight}.xml", encoding="utf-8")
