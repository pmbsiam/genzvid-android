#!/usr/bin/env python3
"""Integrity checks for the GEN Z VID native Android scope inventory.

This is deliberately NOT a feature-completion test. Source-catalogue labels are
not treated as proof that a feature works in the Android app.
"""
from __future__ import annotations

import json
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CATALOG = ROOT / "app/src/main/assets/feature_catalog.json"
LEGAL = ROOT / "app/src/main/assets/legal_pages.json"
MANIFEST = ROOT / "app/src/main/AndroidManifest.xml"
JAVA_ROOT = ROOT / "app/src/main/java"


def fail(message: str) -> None:
    print(f"FAIL: {message}", file=sys.stderr)
    raise SystemExit(1)


def main() -> None:
    for required in (CATALOG, LEGAL, MANIFEST):
        if not required.is_file():
            fail(f"required project file missing: {required.relative_to(ROOT)}")

    catalog = json.loads(CATALOG.read_text(encoding="utf-8"))
    features = catalog.get("features")
    if not isinstance(features, list):
        fail("feature_catalog.json must contain a features array")
    if len(features) != 929:
        fail(f"expected exactly 929 catalogue entries, found {len(features)}")

    ids = [item.get("id") for item in features]
    if any(not isinstance(value, str) or not value for value in ids):
        fail("every feature must have a non-empty string id")
    if len(set(ids)) != len(ids):
        fail("feature catalogue contains duplicate IDs")

    categories = {item.get("category") for item in features}
    if None in categories or "" in categories:
        fail("every feature must belong to a named category")

    legal = json.loads(LEGAL.read_text(encoding="utf-8"))
    legal_ids = {item.get("id") for item in legal.get("pages", [])}
    required_legal = {
        "terms-of-service", "privacy-policy", "community-guidelines",
        "copyright-policy", "about", "how-to-use",
    }
    missing_legal = sorted(required_legal - legal_ids)
    if missing_legal:
        fail("missing in-app legal/help pages: " + ", ".join(missing_legal))

    manifest = MANIFEST.read_text(encoding="utf-8")
    if 'android.permission.INTERNET' not in manifest:
        fail("Android manifest must declare INTERNET")
    if not JAVA_ROOT.is_dir():
        fail("native Kotlin source directory is missing")

    # Reject accidental WebView-based implementation. AndroidView is allowed
    # for native platform widgets such as Media3 PlayerView.
    webview_hits = []
    for source in JAVA_ROOT.rglob("*.kt"):
        text = source.read_text(encoding="utf-8")
        if "android.webkit.WebView" in text or "WebView(" in text:
            webview_hits.append(str(source.relative_to(ROOT)))
    if webview_hits:
        fail("WebView references found: " + ", ".join(webview_hits))

    counts: dict[str, int] = {}
    for item in features:
        label = item.get("status", "Unlabelled")
        counts[label] = counts.get(label, 0) + 1

    print("PASS: catalogue integrity")
    print(f"Catalogue entries: {len(features)}")
    print(f"Unique feature IDs: {len(set(ids))}")
    print(f"Feature categories: {len(categories)}")
    print(f"In-app legal/help pages: {len(required_legal)}")
    print("WebView references: 0")
    print("Source inventory labels (NOT Android verification):")
    for label, count in sorted(counts.items()):
        print(f"  {label}: {count}")
    print("NOTE: this audit does not certify feature implementation or release readiness.")


if __name__ == "__main__":
    main()
