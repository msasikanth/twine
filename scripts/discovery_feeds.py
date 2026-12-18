#!/usr/bin/env python3
"""CLI tool to validate, health-check, and add feeds to Twine's discovery catalog."""

from __future__ import annotations

import argparse
import concurrent.futures
import gzip
import html
import json
import os
import re
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
import zlib
from html.parser import HTMLParser
from pathlib import Path
from typing import Any

FEEDS_PATH = "shared/src/commonMain/composeResources/files/discovery_feeds.json"
COLLECTIONS_PATH = "shared/src/commonMain/composeResources/files/discovery_collections.json"
USER_AGENT = "Mozilla/5.0 (compatible; TwineRSS/1.0; +https://github.com/msasikanth/twine)"

FEED_MIME_TYPES = {
    "application/rss+xml",
    "application/atom+xml",
    "application/feed+json",
    "application/json",
    "application/rdf+xml",
    "text/xml",
    "application/xml",
}

TAG_RE = re.compile(r"<[^>]+>")
WHITESPACE_RE = re.compile(r"\s+")
SLUG_RE = re.compile(r"^[a-z0-9]+(?:-[a-z0-9]+)*$")


def normalize_link(url: str) -> str:
    return url.strip().rstrip("/").lower()


def is_http_url(url: Any) -> bool:
    if not isinstance(url, str):
        return False
    parsed = urllib.parse.urlparse(url.strip())
    return parsed.scheme in {"http", "https"} and bool(parsed.netloc)


def clean_text(raw: str | None, max_length: int = 280) -> str:
    if not raw:
        return ""
    unescaped = html.unescape(raw)
    stripped = TAG_RE.sub(" ", unescaped)
    collapsed = WHITESPACE_RE.sub(" ", html.unescape(stripped)).strip()
    if len(collapsed) <= max_length:
        return collapsed
    cut = collapsed[: max_length - 1].rsplit(" ", 1)[0]
    return f"{cut}…"


def decompress_body(raw_bytes: bytes, content_encoding: str | None) -> bytes:
    encoding = (content_encoding or "").lower()
    if "gzip" in encoding or raw_bytes[:2] == b"\x1f\x8b":
        try:
            return gzip.decompress(raw_bytes)
        except Exception:
            pass
    if "deflate" in encoding:
        for wbits in (zlib.MAX_WBITS, -zlib.MAX_WBITS):
            try:
                return zlib.decompress(raw_bytes, wbits)
            except Exception:
                pass
    return raw_bytes


class Redirect308Handler(urllib.request.HTTPRedirectHandler):
    def http_error_308(self, req, fp, code, msg, headers):
        return self.http_error_302(req, fp, 307, msg, headers)


_OPENER = urllib.request.build_opener(Redirect308Handler())


def fetch_url(url: str, timeout: int = 15, retries: int = 2, max_bytes: int = 2_000_000) -> tuple[int, str, str, str]:
    """Fetch URL and return (status_code, final_url, content_type, decoded_text)."""
    last_exc: Exception | None = None
    for attempt in range(retries + 1):
        req = urllib.request.Request(
            url,
            headers={
                "User-Agent": USER_AGENT,
                "Accept": "application/rss+xml, application/atom+xml, application/feed+json, application/xml, text/xml, text/html;q=0.8, */*;q=0.5",
                "Accept-Encoding": "gzip, deflate",
            },
        )
        try:
            with _OPENER.open(req, timeout=timeout) as resp:
                status = getattr(resp, "status", 200) or 200
                final_url = resp.geturl() or url
                content_type = (resp.headers.get("Content-Type") or "").lower()
                content_encoding = resp.headers.get("Content-Encoding")
                raw_bytes = resp.read(max_bytes)
                raw_bytes = decompress_body(raw_bytes, content_encoding)
                text = raw_bytes.decode("utf-8", errors="replace").lstrip("\ufeff").strip()
                return status, final_url, content_type, text
        except urllib.error.HTTPError as exc:
            last_exc = exc
            if exc.code >= 500 and attempt < retries:
                time.sleep(0.5 * (attempt + 1))
                continue
            raise
        except Exception as exc:
            last_exc = exc
            if attempt < retries:
                time.sleep(0.5 * (attempt + 1))
                continue
            raise
    assert last_exc is not None
    raise last_exc


def detect_feed_format(text: str) -> str | None:
    """Return 'xml', 'json', or None if the payload does not look like a valid feed."""
    if not text:
        return None
    head = text[:1200].lower()
    if head.startswith("{"):
        try:
            parsed = json.loads(text)
            if isinstance(parsed, dict):
                version = str(parsed.get("version", ""))
                if version.startswith("https://jsonfeed.org/version/") or isinstance(parsed.get("items"), list):
                    return "json"
        except Exception:
            return None
        return None

    if any(marker in head for marker in ("<rss", "<feed", "<rdf:rdf", "<?xml")):
        # Guard against HTML pages that start with <?xml
        if "<html" in head and "<rss" not in head and "<feed" not in head and "<rdf:rdf" not in head:
            return None
        if "<rss" in head or "<feed" in head or "<rdf:rdf" in head:
            return "xml"
    return None


class AlternateFeedParser(HTMLParser):
    def __init__(self, base_url: str) -> None:
        super().__init__()
        self.base_url = base_url
        self.feed_links: list[tuple[str, str]] = []
        self.title: str = ""
        self._in_title = False
        self.description: str = ""

    def handle_starttag(self, tag: str, attrs: list[tuple[str, str | None]]) -> None:
        attr_map = {k.lower(): (v or "") for k, v in attrs}
        if tag.lower() == "link":
            rels = {r.lower() for r in attr_map.get("rel", "").split()}
            link_type = attr_map.get("type", "").split(";")[0].strip().lower()
            href = attr_map.get("href", "").strip()
            if "alternate" in rels and link_type in FEED_MIME_TYPES and href:
                abs_url = urllib.parse.urljoin(self.base_url, href)
                self.feed_links.append((link_type, abs_url))
        elif tag.lower() == "meta":
            name = attr_map.get("name", "").lower()
            prop = attr_map.get("property", "").lower()
            if (name == "description" or prop == "og:description") and not self.description:
                self.description = attr_map.get("content", "").strip()
        elif tag.lower() == "title":
            self._in_title = True

    def handle_endtag(self, tag: str) -> None:
        if tag.lower() == "title":
            self._in_title = False

    def handle_data(self, data: str) -> None:
        if self._in_title:
            self.title += data


def _local_name(tag: str) -> str:
    return tag.split("}", 1)[-1].lower()


def _find_direct_child_text(element: ET.Element, *names: str) -> str:
    targets = {n.lower() for n in names}
    for child in element:
        if _local_name(child.tag) in targets and child.text:
            text = child.text.strip()
            if text:
                return text
    return ""


def parse_feed_metadata(text: str, feed_url: str) -> dict[str, Any]:
    fmt = detect_feed_format(text)
    if fmt == "json":
        data = json.loads(text)
        homepage = str(data.get("home_page_url") or "").strip()
        if not is_http_url(homepage):
            parsed = urllib.parse.urlparse(feed_url)
            homepage = f"{parsed.scheme}://{parsed.netloc}"
        host = urllib.parse.urlparse(homepage).netloc
        icon = str(data.get("icon") or data.get("favicon") or "").strip()
        if not is_http_url(icon) and host:
            icon = f"https://icon.horse/icon/{host}"
        return {
            "name": clean_text(str(data.get("title") or host), max_length=120),
            "link": feed_url,
            "description": clean_text(str(data.get("description") or "")),
            "homepageLink": homepage,
            "icon": icon,
            "useFeedIcon": False,
        }

    # XML feed (RSS, Atom, RDF)
    root = ET.fromstring(text)
    root_name = _local_name(root.tag)
    container = root
    if root_name == "rss":
        for child in root:
            if _local_name(child.tag) == "channel":
                container = child
                break
    elif root_name == "rdf":
        for child in root:
            if _local_name(child.tag) == "channel":
                container = child
                break

    title = _find_direct_child_text(container, "title")
    description = _find_direct_child_text(container, "description", "subtitle", "tagline")

    homepage = ""
    if root_name == "feed":
        for child in container:
            if _local_name(child.tag) == "link":
                rel = (child.attrib.get("rel") or "alternate").lower()
                href = (child.attrib.get("href") or "").strip()
                if rel == "alternate" and is_http_url(href):
                    homepage = href
                    break
                if not homepage and rel != "self" and is_http_url(href):
                    homepage = href
    else:
        for child in container:
            if _local_name(child.tag) == "link" and child.text and is_http_url(child.text.strip()):
                homepage = child.text.strip()
                break

    if not is_http_url(homepage):
        parsed = urllib.parse.urlparse(feed_url)
        homepage = f"{parsed.scheme}://{parsed.netloc}"

    icon = ""
    for child in container:
        lname = _local_name(child.tag)
        if lname == "image":
            if child.text and is_http_url(child.text.strip()):
                icon = child.text.strip()
                break
            url_text = _find_direct_child_text(child, "url")
            if is_http_url(url_text):
                icon = url_text
                break
            href = (child.attrib.get("href") or "").strip()
            if is_http_url(href):
                icon = href
                break
        elif lname in {"icon", "logo"}:
            if child.text and is_http_url(child.text.strip()):
                icon = child.text.strip()
                break

    host = urllib.parse.urlparse(homepage).netloc
    if not is_http_url(icon) and host:
        icon = f"https://icon.horse/icon/{host}"

    return {
        "name": clean_text(title or host, max_length=120),
        "link": feed_url,
        "description": clean_text(description),
        "homepageLink": homepage,
        "icon": icon,
        "useFeedIcon": False,
    }


def load_json(path: Path) -> Any:
    with path.open("r", encoding="utf-8") as fh:
        return json.load(fh)


def write_json(path: Path, data: Any) -> None:
    with path.open("w", encoding="utf-8") as fh:
        json.dump(data, fh, indent=2, ensure_ascii=False)
        fh.write("\n")


def validate_catalog(feeds_path: Path, collections_path: Path | None) -> tuple[list[str], int, int, int]:
    errors: list[str] = []
    if not feeds_path.exists():
        return [f"Missing feeds file: {feeds_path}"], 0, 0, 0

    try:
        groups = load_json(feeds_path)
    except Exception as exc:
        return [f"Invalid JSON in {feeds_path}: {exc}"], 0, 0, 0

    if not isinstance(groups, list) or not groups:
        return [f"{feeds_path} must be a non-empty JSON array"], 0, 0, 0

    seen_categories: set[str] = set()
    seen_links: dict[str, tuple[str, str]] = {}
    total_feeds = 0

    for idx, group in enumerate(groups):
        if not isinstance(group, dict):
            errors.append(f"Group #{idx} is not an object")
            continue
        cat_name = group.get("name")
        if not isinstance(cat_name, str) or not cat_name.strip():
            errors.append(f"Group #{idx} has empty or invalid 'name'")
            continue
        cat_key = cat_name.strip().lower()
        if cat_key in seen_categories:
            errors.append(f"Duplicate category name: '{cat_name}'")
        seen_categories.add(cat_key)

        feeds = group.get("feeds")
        if not isinstance(feeds, list) or not feeds:
            errors.append(f"Category '{cat_name}' must contain a non-empty 'feeds' array")
            continue

        for f_idx, feed in enumerate(feeds):
            total_feeds += 1
            if not isinstance(feed, dict):
                errors.append(f"[{cat_name}] feed #{f_idx} is not an object")
                continue

            name = feed.get("name")
            link = feed.get("link")
            description = feed.get("description")
            homepage = feed.get("homepageLink")
            icon = feed.get("icon")
            use_feed_icon = feed.get("useFeedIcon")

            if not isinstance(name, str) or not name.strip():
                errors.append(f"[{cat_name}] feed #{f_idx} missing non-empty 'name'")
            if not is_http_url(link):
                errors.append(f"[{cat_name}] '{name}' has invalid 'link': {link!r}")
            else:
                norm = normalize_link(link)
                if norm in seen_links:
                    prev_cat, prev_name = seen_links[norm]
                    errors.append(
                        f"Duplicate feed link '{link}' in [{cat_name}] '{name}' (already in [{prev_cat}] '{prev_name}')"
                    )
                else:
                    seen_links[norm] = (cat_name, str(name))

            if not isinstance(description, str):
                errors.append(f"[{cat_name}] '{name}' 'description' must be a string")
            if not is_http_url(homepage):
                errors.append(f"[{cat_name}] '{name}' has invalid 'homepageLink': {homepage!r}")
            if not isinstance(icon, str):
                errors.append(f"[{cat_name}] '{name}' 'icon' must be a string")
            if not isinstance(use_feed_icon, bool):
                errors.append(f"[{cat_name}] '{name}' 'useFeedIcon' must be a boolean")

    total_collections = 0
    if collections_path is not None and collections_path.exists():
        try:
            collections = load_json(collections_path)
        except Exception as exc:
            errors.append(f"Invalid JSON in {collections_path}: {exc}")
            return errors, len(groups), total_feeds, 0

        if not isinstance(collections, list):
            errors.append(f"{collections_path} must be a JSON array")
            return errors, len(groups), total_feeds, 0

        seen_ids: set[str] = set()
        for c_idx, col in enumerate(collections):
            total_collections += 1
            if not isinstance(col, dict):
                errors.append(f"Collection #{c_idx} is not an object")
                continue
            cid = col.get("id")
            cname = col.get("name")
            cdesc = col.get("description")
            feed_links = col.get("feedLinks")

            if not isinstance(cid, str) or not SLUG_RE.match(cid):
                errors.append(f"Collection #{c_idx} has invalid slug 'id': {cid!r}")
            elif cid in seen_ids:
                errors.append(f"Duplicate collection id: '{cid}'")
            else:
                seen_ids.add(cid)

            if not isinstance(cname, str) or not cname.strip():
                errors.append(f"Collection '{cid}' has empty 'name'")
            if not isinstance(cdesc, str) or not cdesc.strip():
                errors.append(f"Collection '{cid}' has empty 'description'")

            if not isinstance(feed_links, list) or not (3 <= len(feed_links) <= 10):
                errors.append(f"Collection '{cid}' must have 3-10 'feedLinks'")
                continue

            col_seen: set[str] = set()
            for raw_link in feed_links:
                if not is_http_url(raw_link):
                    errors.append(f"Collection '{cid}' has invalid feedLink: {raw_link!r}")
                    continue
                norm = normalize_link(raw_link)
                if norm in col_seen:
                    errors.append(f"Collection '{cid}' contains duplicate feedLink: {raw_link}")
                col_seen.add(norm)
                if norm not in seen_links:
                    errors.append(
                        f"Collection '{cid}' references feedLink not found in discovery_feeds.json: {raw_link}"
                    )

    return errors, len(groups), total_feeds, total_collections


def load_git_base_links(base_ref: str, feeds_rel_path: str) -> set[str] | None:
    try:
        proc = subprocess.run(
            ["git", "show", f"{base_ref}:{feeds_rel_path}"],
            check=True,
            capture_output=True,
            text=True,
        )
        base_groups = json.loads(proc.stdout)
    except Exception:
        return None

    links: set[str] = set()
    for group in base_groups:
        for feed in group.get("feeds", []):
            link = feed.get("link")
            if isinstance(link, str):
                links.add(normalize_link(link))
    return links


def check_single_feed(item: tuple[str, str, str], timeout: int, retries: int) -> tuple[str, str, str, int, str]:
    cat, name, url = item
    try:
        status, _, _, text = fetch_url(url, timeout=timeout, retries=retries)
        fmt = detect_feed_format(text)
        if fmt is None:
            snippet = clean_text(text[:200], max_length=120)
            return cat, name, url, status, f"NOT_A_FEED: {snippet}"
        return cat, name, url, status, "OK"
    except urllib.error.HTTPError as exc:
        return cat, name, url, exc.code, f"HTTP_ERROR: {exc.reason}"
    except Exception as exc:
        return cat, name, url, 0, f"ERROR: {exc}"


def cmd_validate(args: argparse.Namespace) -> int:
    feeds_path = Path(args.feeds)
    collections_path = Path(args.collections) if args.collections else None
    errors, cat_count, feed_count, col_count = validate_catalog(feeds_path, collections_path)
    if errors:
        print(f"Validation failed with {len(errors)} error(s):", file=sys.stderr)
        for err in errors:
            print(f"  - {err}", file=sys.stderr)
        return 1
    print(f"Validation passed: {cat_count} categories, {feed_count} feeds, {col_count} collections.")
    return 0


def cmd_check(args: argparse.Namespace) -> int:
    feeds_path = Path(args.feeds)
    groups = load_json(feeds_path)

    all_items: list[tuple[str, str, str]] = []
    for group in groups:
        cat_name = group["name"]
        for feed in group["feeds"]:
            all_items.append((cat_name, feed["name"], feed["link"]))

    items_to_check = all_items
    if args.only_links:
        wanted = {normalize_link(u) for u in args.only_links}
        items_to_check = [item for item in all_items if normalize_link(item[2]) in wanted]
    elif args.git_diff:
        base_links = load_git_base_links(args.git_diff, args.feeds)
        if base_links is not None:
            items_to_check = [item for item in all_items if normalize_link(item[2]) not in base_links]
            print(f"Git diff against {args.git_diff}: {len(items_to_check)} new/modified feed(s) to check.")
        else:
            print(f"Could not read {args.feeds} from {args.git_diff}; checking all {len(all_items)} feeds.")

    if not items_to_check:
        print("No feeds to check.")
        return 0

    print(f"Checking {len(items_to_check)} feed(s) (concurrency={args.concurrency}, timeout={args.timeout}s)...")
    with concurrent.futures.ThreadPoolExecutor(max_workers=args.concurrency) as executor:
        results = list(
            executor.map(lambda item: check_single_feed(item, args.timeout, args.retries), items_to_check)
        )

    failed = [r for r in results if r[4] != "OK"]
    passed_count = len(results) - len(failed)
    print(f"Passed: {passed_count}/{len(results)}")

    if failed:
        print(f"Failed: {len(failed)}", file=sys.stderr)
        for cat, name, url, status, reason in failed:
            print(f"  - [{cat}] {name} | {url} | status={status} | {reason}", file=sys.stderr)

    summary_lines = [
        "### Discovery Feeds Check",
        "",
        f"- Checked: **{len(results)}**",
        f"- Passed: **{passed_count}**",
        f"- Failed: **{len(failed)}**",
    ]
    if failed:
        summary_lines.extend(["", "| Category | Feed | URL | Status | Reason |", "| --- | --- | --- | --- | --- |"])
        for cat, name, url, status, reason in failed:
            safe_reason = reason.replace("|", "\\|")
            summary_lines.append(f"| {cat} | {name} | {url} | {status} | {safe_reason} |")
    summary_text = "\n".join(summary_lines) + "\n"

    if args.markdown_summary:
        Path(args.markdown_summary).write_text(summary_text, encoding="utf-8")
    elif args.github_summary and os.environ.get("GITHUB_STEP_SUMMARY"):
        with open(os.environ["GITHUB_STEP_SUMMARY"], "a", encoding="utf-8") as fh:
            fh.write(summary_text)

    return 1 if failed else 0


def resolve_feed_url_and_metadata(url: str, timeout: int, retries: int) -> dict[str, Any]:
    _, final_url, _, text = fetch_url(url, timeout=timeout, retries=retries)
    fmt = detect_feed_format(text)
    if fmt is not None:
        return parse_feed_metadata(text, final_url)

    parser = AlternateFeedParser(final_url)
    parser.feed(text)
    if not parser.feed_links:
        raise ValueError(f"URL did not return a valid feed or advertise an RSS/Atom/JSON feed link: {final_url}")

    for _, candidate_url in parser.feed_links:
        try:
            _, cand_final_url, _, cand_text = fetch_url(candidate_url, timeout=timeout, retries=retries)
            if detect_feed_format(cand_text) is not None:
                meta = parse_feed_metadata(cand_text, cand_final_url)
                if not meta["description"] and parser.description:
                    meta["description"] = clean_text(parser.description)
                return meta
        except Exception:
            continue

    raise ValueError(f"Advertised feed links on {final_url} could not be fetched or parsed")


def cmd_add(args: argparse.Namespace) -> int:
    feeds_path = Path(args.feeds)
    groups: list[dict[str, Any]] = load_json(feeds_path)

    existing_links = {
        normalize_link(feed["link"]): (group["name"], feed["name"])
        for group in groups
        for feed in group["feeds"]
    }

    target_group: dict[str, Any] | None = None
    for group in groups:
        if group["name"].strip().lower() == args.category.strip().lower():
            target_group = group
            break

    if target_group is None:
        target_group = {"name": args.category.strip(), "feeds": []}
        groups.append(target_group)

    added_entries: list[dict[str, Any]] = []
    exit_code = 0

    for raw_url in args.urls:
        try:
            meta = resolve_feed_url_and_metadata(raw_url.strip(), timeout=args.timeout, retries=args.retries)
        except Exception as exc:
            print(f"Failed to resolve {raw_url}: {exc}", file=sys.stderr)
            exit_code = 1
            continue

        if args.name and len(args.urls) == 1:
            meta["name"] = args.name.strip()
        if args.description and len(args.urls) == 1:
            meta["description"] = args.description.strip()
        if args.icon and len(args.urls) == 1:
            meta["icon"] = args.icon.strip()
        if args.use_feed_icon:
            meta["useFeedIcon"] = True

        norm = normalize_link(meta["link"])
        if norm in existing_links:
            prev_cat, prev_name = existing_links[norm]
            print(f"Skipping duplicate {meta['link']} (already exists in [{prev_cat}] {prev_name})")
            continue

        existing_links[norm] = (target_group["name"], meta["name"])
        target_group["feeds"].append(meta)
        added_entries.append(meta)
        print(f"Prepared [{target_group['name']}] {meta['name']} -> {meta['link']}")

    if not added_entries:
        return exit_code

    if args.dry_run:
        print("Dry run enabled; not modifying files:")
        print(json.dumps(added_entries, indent=2, ensure_ascii=False))
        return exit_code

    write_json(feeds_path, groups)
    print(f"Added {len(added_entries)} feed(s) to {feeds_path}.")
    return exit_code


def build_parser() -> argparse.ArgumentParser:
    parser = argparse.ArgumentParser(description="Manage Twine discovery feeds and collections.")
    parser.add_argument("--feeds", default=FEEDS_PATH, help="Path to discovery_feeds.json")
    parser.add_argument("--collections", default=COLLECTIONS_PATH, help="Path to discovery_collections.json")

    subparsers = parser.add_subparsers(dest="command", required=True)

    validate_parser = subparsers.add_parser("validate", help="Validate JSON schema, uniqueness, and collection links")
    validate_parser.set_defaults(func=cmd_validate)

    check_parser = subparsers.add_parser("check", help="Check live feed URLs for availability and valid feed content")
    check_parser.add_argument("--concurrency", type=int, default=20)
    check_parser.add_argument("--timeout", type=int, default=15)
    check_parser.add_argument("--retries", type=int, default=2)
    check_parser.add_argument("--git-diff", default=None, help="Check only feeds added/modified vs git ref")
    check_parser.add_argument("--markdown-summary", default=None, help="Write markdown report to path")
    check_parser.add_argument("--github-summary", action="store_true", help="Append report to GITHUB_STEP_SUMMARY")
    check_parser.add_argument("--only-links", nargs="*", default=None, help="Specific feed URLs to check")
    check_parser.set_defaults(func=cmd_check)

    add_parser = subparsers.add_parser("add", help="Fetch metadata from feed or site URLs and append to category")
    add_parser.add_argument("urls", nargs="+", help="Feed or website URLs")
    add_parser.add_argument("--category", required=True, help="Target category name")
    add_parser.add_argument("--name", default=None, help="Override feed name (single URL only)")
    add_parser.add_argument("--description", default=None, help="Override description (single URL only)")
    add_parser.add_argument("--icon", default=None, help="Override icon URL (single URL only)")
    add_parser.add_argument("--use-feed-icon", action="store_true", help="Set useFeedIcon=true")
    add_parser.add_argument("--timeout", type=int, default=15)
    add_parser.add_argument("--retries", type=int, default=2)
    add_parser.add_argument("--dry-run", action="store_true")
    add_parser.set_defaults(func=cmd_add)

    return parser


def main() -> int:
    parser = build_parser()
    args = parser.parse_args()
    return args.func(args)


if __name__ == "__main__":
    raise SystemExit(main())
