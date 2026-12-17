# Supplier catalogue → Shopify import

Turns a supplier's price list into a ready-to-upload Shopify products CSV.

- Reads any delimiter (`,` `;` tab) and comma or dot decimals
- Groups colour/size variants under one product, single items get "Default Title"
- Applies your markup and price ending (cost 7.50 × 2.2 → **16.99**)
- Keeps stock levels, SKUs, images (each image once per product), description, vendor, type, tags
- Optional: skip out-of-stock variants

```
python convert.py sample_supplier.csv shopify_import.csv --markup 2.2 --round .99
```

Then Shopify Admin → Products → Import → upload `shopify_import.csv`.
`shopify_import_example.csv` is the output for the included sample.

Custom versions: your supplier's exact columns, nightly re-import of prices and stock, price-change alerts.
