"""
Supplier catalogue -> Shopify product import CSV.

Takes a supplier price list (any delimiter, comma or dot decimals), groups
size/colour variants under one product, applies your markup and rounding,
and writes a file you can upload in Shopify Admin > Products > Import.

Usage:
  python convert.py sample_supplier.csv shopify_import.csv --markup 2.2 --round .99
"""
import argparse
import csv
import math
import re
from collections import OrderedDict

SHOPIFY_HEADER = [
    "Handle", "Title", "Body (HTML)", "Vendor", "Product Category", "Type", "Tags", "Published",
    "Option1 Name", "Option1 Value", "Option2 Name", "Option2 Value",
    "Variant SKU", "Variant Inventory Tracker", "Variant Inventory Qty",
    "Variant Inventory Policy", "Variant Fulfillment Service", "Variant Price",
    "Variant Requires Shipping", "Variant Taxable", "Image Src", "Image Position", "Status",
]


def sniff_rows(path):
    with open(path, newline="", encoding="utf-8-sig") as f:
        sample = f.read(4096)
        f.seek(0)
        dialect = csv.Sniffer().sniff(sample, delimiters=",;\t|")
        return list(csv.DictReader(f, dialect=dialect))


def to_number(text):
    text = (text or "").strip().replace(" ", "")
    if "," in text and "." not in text:
        text = text.replace(",", ".")
    text = re.sub(r"[^0-9.\-]", "", text)
    return float(text) if text else 0.0


def retail_price(cost, markup, ending):
    raw = cost * markup
    if ending is None:
        return round(raw, 2)
    return math.floor(raw) + ending if raw - math.floor(raw) <= ending else math.ceil(raw) + ending


def handle_for(title):
    return re.sub(r"[^a-z0-9]+", "-", title.lower()).strip("-")


def convert(rows, markup=2.0, ending=0.99, hide_out_of_stock=False):
    products = OrderedDict()
    for r in rows:
        title = r["Product Name"].strip()
        products.setdefault(handle_for(title), []).append(r)

    out = []
    for handle, variants in products.items():
        has_colour = any((v.get("Colour") or "").strip() for v in variants)
        has_size = any((v.get("Size") or "").strip() for v in variants)
        opt1 = "Color" if has_colour else ("Size" if has_size else "Title")
        opt2 = "Size" if has_colour and has_size else ""
        seen_images = []  # images already attached to this product
        for v in variants:
            stock = int(to_number(v.get("Stock")))
            if hide_out_of_stock and stock <= 0:
                continue
            first = not out or out[-1]["Handle"] != handle
            image = (v.get("Image URL") or "").strip()
            new_image = bool(image) and image not in seen_images
            if new_image:
                seen_images.append(image)
            row = dict.fromkeys(SHOPIFY_HEADER, "")
            row.update({
                "Handle": handle,
                "Option1 Value": (v.get("Colour") if opt1 == "Color" else v.get("Size") if opt1 == "Size" else "Default Title") or "",
                "Option2 Value": (v.get("Size") or "") if opt2 else "",
                "Variant SKU": v["SKU"].strip(),
                "Variant Inventory Tracker": "shopify",
                "Variant Inventory Qty": stock,
                "Variant Inventory Policy": "deny",
                "Variant Fulfillment Service": "manual",
                "Variant Price": f"{retail_price(to_number(v.get('Wholesale Price')), markup, ending):.2f}",
                "Variant Requires Shipping": "TRUE",
                "Variant Taxable": "TRUE",
                "Image Src": image if new_image else "",
                "Image Position": len(seen_images) if new_image else "",
            })
            if first:
                row.update({
                    "Title": v["Product Name"].strip(),
                    "Body (HTML)": f"<p>{(v.get('Description') or '').strip()}</p>",
                    "Vendor": (v.get("Brand") or "").strip(),
                    "Type": (v.get("Category") or "").strip(),
                    "Tags": ", ".join(t for t in [(v.get("Brand") or "").strip(), (v.get("Category") or "").strip()] if t),
                    "Published": "TRUE",
                    "Option1 Name": opt1,
                    "Option2 Name": opt2,
                    "Status": "active",
                })
            out.append(row)
    return out


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("source")
    p.add_argument("target")
    p.add_argument("--markup", type=float, default=2.0, help="retail = cost x markup (default 2.0)")
    p.add_argument("--round", dest="ending", type=float, default=0.99, help="price ending, e.g. .99; -1 to disable")
    p.add_argument("--hide-out-of-stock", action="store_true")
    a = p.parse_args()
    ending = None if a.ending < 0 else a.ending
    rows = convert(sniff_rows(a.source), a.markup, ending, a.hide_out_of_stock)
    with open(a.target, "w", newline="", encoding="utf-8") as f:
        w = csv.DictWriter(f, fieldnames=SHOPIFY_HEADER)
        w.writeheader()
        w.writerows(rows)
    products = len({r["Handle"] for r in rows})
    print(f"Wrote {len(rows)} variants in {products} products to {a.target}")


if __name__ == "__main__":
    main()
