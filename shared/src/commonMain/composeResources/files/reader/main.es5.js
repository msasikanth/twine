/*
 * Copyright 2025 Sasikanth Miriyampalli
 *
 * Licensed under the GPL, Version 3.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.gnu.org/licenses/gpl-3.0.en.html
 *
 */

/** * Combined junk selectors for performance
 */
var JUNK_SELECTORS = [
  ".share", ".social", ".ad", ".promo", ".related", ".newsletter-widget",
  ".sharedaddy", ".jp-relatedposts", ".share-links", ".share-tools",
  ".social-share", ".share-container", ".entry-utility", ".post-tags",
  ".post-categories", ".subscription-widget-container", ".sub-button-container",
  // Vox Media's "Duet" design system (The Verge, Polygon, Eater, SB Nation...)
  // places recirculation rails, section headers and ads inside the same
  // <article> element as the story, so Readability scores them as part of the
  // body. These class names are the design system's own, not build hashes.
  ".duet--layout--rail", ".duet--layout--header-pattern",
  ".duet--layout--article-recirc", ".duet--layout--article-recirc-color-container",
  ".duet--ad--native-ad-rail", ".duet--ad--native-ad-linkset",
  ".duet--cta--newsletter", ".duet--article--share-buttons",
  ".duet--navigation--footer", ".duet--navigation--sticky-nav"
].join(",");


// HtmlUnit's DOMParser builds a windowless document (enclosing window is
// explicitly null), but it still tries to construct a live FrameWindow the
// moment it parses a real <iframe>/<frame> tag, which NPEs on the null
// parent window - and the same crash happens later if a real iframe tag is
// created any other way (e.g. Readability's own iframe handling), since the
// window stays null for the document's whole lifetime. Renaming the tag
// before parsing keeps HtmlUnit from ever recognizing it as a frame element.
var IFRAME_TAG = "twine-iframe";

function neutralizeIframeTags(html) {
  return html.replace(/<(\/?)i?frame\b/gi, "<$1" + IFRAME_TAG);
}

var DIRECT_VIDEO_EXTENSION_REGEX = /\.(mp4|m4v|webm|mov|mkv|m3u8)$/i;
var YOUTUBE_IFRAME_REGEX =
  /^(?:https?:)?\/\/(?:(?:www|m|music)\.)?(?:youtube(?:-nocookie)?\.com\/(?:watch\?(?:[^&]*&)*v=|embed\/|shorts\/|live\/|v\/)|youtu\.be\/)[\w\-]{11}/i;
var YOUTUBE_VIDEO_ID_REGEX =
  /^(?:https?:)?\/\/(?:(?:www|m|music)\.)?(?:youtube(?:-nocookie)?\.com\/(?:watch\?(?:[^&]*&)*v=|embed\/|shorts\/|live\/|v\/)|youtu\.be\/)([\w\-]{11})(?:[?&#/].*)?$/i;
var VIMEO_IFRAME_REGEX =
  /^(?:https?:)?\/\/(?:www\.|player\.)?vimeo\.com\/(?:(?:channels\/[^/]+\/|groups\/[^/]+\/videos\/|album\/\d+\/video\/|video\/)?\d+)/i;
var VIMEO_VIDEO_ID_REGEX =
  /^(?:https?:)?\/\/(?:www\.|player\.)?vimeo\.com\/(?:(?:channels\/[^/]+\/|groups\/[^/]+\/videos\/|album\/\d+\/video\/|video\/)?(\d+))(?:[/?#].*)?$/i;
var PEERTUBE_IFRAME_REGEX =
  /^https?:\/\/[^/]+\/(?:videos\/(?:watch|embed)\/[A-Za-z0-9_-]+|w\/[A-Za-z0-9]{6,})(?:[/?#].*)?$/i;
var PEERTUBE_VIDEO_ID_REGEX =
  /^https?:\/\/([^/]+)\/(?:videos\/(?:watch|embed)\/([A-Za-z0-9_-]+)|w\/([A-Za-z0-9]{6,}))(?:[/?#].*)?$/i;
var RESERVED_YOUTUBE_IDS = { videoseries: 1, live_stream: 1 };

function resolveAbsoluteUrl(rawUrl, baseURI) {
  if (!rawUrl) return "";
  var trimmed = rawUrl.replace(/^\s+|\s+$/g, "");
  if (!trimmed) return "";

  if (/^(?:blob|data|javascript|about):/i.test(trimmed)) {
    return "";
  }

  if (trimmed.indexOf("//") === 0) {
    return "https:" + trimmed;
  }

  if (/^https?:\/\//i.test(trimmed)) {
    return trimmed;
  }

  if (/^[a-zA-Z][a-zA-Z0-9+\-.]*:/.test(trimmed)) {
    return "";
  }

  if (baseURI && /^https?:\/\//i.test(baseURI)) {
    try {
      var resolved = new URL(trimmed, baseURI).href;
      if (/^https?:\/\//i.test(resolved)) {
        return resolved;
      }
    } catch (e) {
      return "";
    }
  }

  return "";
}

function isDirectVideoUrl(url) {
  if (!url) return false;
  var path = url.split("?")[0].split("#")[0];
  return DIRECT_VIDEO_EXTENSION_REGEX.test(path);
}

function isVideoIframeUrl(url) {
  if (!url) return false;
  return (
    YOUTUBE_IFRAME_REGEX.test(url) ||
    VIMEO_IFRAME_REGEX.test(url) ||
    PEERTUBE_IFRAME_REGEX.test(url) ||
    isDirectVideoUrl(url)
  );
}

function canonicalVideoKey(url, baseURI) {
  var resolved = resolveAbsoluteUrl(url, baseURI);
  if (!resolved) return "";

  var ytMatch = resolved.match(YOUTUBE_VIDEO_ID_REGEX);
  if (ytMatch && ytMatch[1] && !RESERVED_YOUTUBE_IDS[ytMatch[1].toLowerCase()]) {
    return "yt:" + ytMatch[1];
  }

  var vimeoMatch = resolved.match(VIMEO_VIDEO_ID_REGEX);
  if (vimeoMatch && vimeoMatch[1]) {
    return "vimeo:" + vimeoMatch[1];
  }

  var peerTubeMatch = resolved.match(PEERTUBE_VIDEO_ID_REGEX);
  if (peerTubeMatch && peerTubeMatch[1]) {
    var peerTubeId = peerTubeMatch[2] || peerTubeMatch[3];
    if (peerTubeId) {
      return "peertube:" + peerTubeMatch[1].toLowerCase() + ":" + peerTubeId;
    }
  }

  if (isDirectVideoUrl(resolved)) {
    return "video:" + normalizeUrl(resolved, baseURI);
  }

  return "";
}

function removeLeadingBreaks(doc) {
  var root = doc.body || doc;
  var node = nextNodeInTreeOrder(root, root);
  while (node) {
    if (node.nodeType === 1) {
      var tag = node.tagName;
      if (tag === "BR") {
        var next = nextNodeSkippingSubtree(node, root);
        removeElementAndEmptyWrapper(node);
        node = next;
        continue;
      }
      if (EMPTY_SECTION_MEDIA_TAGS[tag]) {
        break;
      }
    } else if (node.nodeType === 3) {
      if ((node.textContent || "").replace(/\s+/g, "") !== "") {
        break;
      }
    }
    node = nextNodeInTreeOrder(node, root);
  }
}

function trimLeadingMarkdownBreaks(markdown) {
  if (!markdown) return markdown;
  return markdown.replace(/^(?:[ \t]*\\?\r?\n)+/, "").replace(/^\s+/, "");
}

function removeElementAndEmptyWrapper(node) {
  var parent = node.parentNode;
  node.remove();
  while (parent && parent.nodeType === 1) {
    var tag = parent.tagName;
    if (tag !== "FIGURE" && tag !== "P" && tag !== "DIV") break;
    if ((parent.textContent || "").replace(/\s+/g, "") !== "") break;
    if (parent.querySelector("img, video, audio, table, picture, embed, object, canvas, " + IFRAME_TAG)) {
      break;
    }
    var nextParent = parent.parentNode;
    parent.remove();
    parent = nextParent;
  }
}

function extractVideoSource(video, baseURI) {
  var directSrc =
    video.getAttribute("src") ||
    video.getAttribute("data-src") ||
    video.getAttribute("data-video-src");
  var resolvedDirect = resolveAbsoluteUrl(directSrc, baseURI);
  if (resolvedDirect) return resolvedDirect;

  var sources = video.querySelectorAll("source");
  var fallbackSrc = "";

  for (var i = 0; i < sources.length; i++) {
    var source = sources[i];
    var rawSourceUrl = source.getAttribute("src") || source.getAttribute("data-src");
    var resolvedSource = resolveAbsoluteUrl(rawSourceUrl, baseURI);
    if (!resolvedSource) continue;

    var type = (source.getAttribute("type") || "").toLowerCase();
    if (
      type.indexOf("mp4") !== -1 ||
      type.indexOf("mpegurl") !== -1 ||
      type.indexOf("webm") !== -1 ||
      isDirectVideoUrl(resolvedSource)
    ) {
      return resolvedSource;
    }

    if (!fallbackSrc) {
      fallbackSrc = resolvedSource;
    }
  }

  return fallbackSrc;
}

function extractVideoTitle(element) {
  var rawTitle =
    element.getAttribute("title") ||
    element.getAttribute("aria-label") ||
    element.getAttribute("data-title") ||
    "";
  return rawTitle.replace(/```/g, "").replace(/\s+/g, " ").trim();
}

function createVideoPlaceholder(doc, src, poster, title, isDirect) {
  var figure = doc.createElement("figure");
  figure.setAttribute("data-twine-video-wrapper", "true");

  var img = doc.createElement("img");
  img.setAttribute("data-twine-video", "true");
  img.setAttribute("data-twine-video-src", src);
  img.setAttribute("src", poster || src);
  if (poster) {
    img.setAttribute("data-twine-video-poster", poster);
  }
  if (title) {
    img.setAttribute("data-twine-video-title", title);
  }
  if (isDirect) {
    img.setAttribute("data-twine-video-direct", "true");
  }

  figure.appendChild(img);
  return figure;
}

function isPureVideoWrapperDiv(container) {
  if (!container || container.tagName !== "DIV") return false;
  if (!container.parentNode || container.parentNode.nodeType !== 1 || container.parentNode.tagName === "HTML") {
    return false;
  }
  if (container.querySelectorAll("[data-twine-video-wrapper]").length < 1) {
    return false;
  }

  var clone = container.cloneNode(true);
  var placeholders = clone.querySelectorAll("[data-twine-video-wrapper], [data-twine-video]");
  for (var i = 0; i < placeholders.length; i++) {
    if (placeholders[i].parentNode) {
      placeholders[i].remove();
    }
  }

  if ((clone.textContent || "").replace(/\s+/g, "") !== "") {
    return false;
  }
  if (clone.querySelector("img, video, audio, table, picture, embed, object, canvas, " + IFRAME_TAG)) {
    return false;
  }

  return true;
}

function liftVideosOutOfWrapperDivs(doc) {
  var placeholders = Array.prototype.slice.call(doc.querySelectorAll("[data-twine-video-wrapper]"));
  for (var i = 0; i < placeholders.length; i++) {
    var placeholder = placeholders[i];
    while (placeholder.parentNode && isPureVideoWrapperDiv(placeholder.parentNode)) {
      var wrapperDiv = placeholder.parentNode;
      var grandParent = wrapperDiv.parentNode;
      var videos = Array.prototype.slice.call(wrapperDiv.querySelectorAll("[data-twine-video-wrapper]"));
      for (var j = 0; j < videos.length; j++) {
        grandParent.insertBefore(videos[j], wrapperDiv);
      }
      wrapperDiv.remove();
    }
  }
}

function replaceVideosWithPlaceholders(doc, heroVideoKey) {
  var videos = Array.prototype.slice.call(doc.querySelectorAll("video"));
  for (var i = 0; i < videos.length; i++) {
    var video = videos[i];
    if (!video.parentNode) continue;

    var src = extractVideoSource(video, doc.baseURI);
    if (!src) {
      video.remove();
      continue;
    }

    if (heroVideoKey && canonicalVideoKey(src, doc.baseURI) === heroVideoKey) {
      removeElementAndEmptyWrapper(video);
      continue;
    }

    var rawPoster = video.getAttribute("poster") || video.getAttribute("data-poster");
    var poster = resolveAbsoluteUrl(rawPoster, doc.baseURI);
    var title = extractVideoTitle(video);
    var placeholder = createVideoPlaceholder(doc, src, poster, title, true);
    video.parentNode.replaceChild(placeholder, video);
  }
}

/**
 * Renamed iframe tags are opaque to Readability's own iframe handling (which
 * expects real "iframe" elements), so swap each one before Readability runs:
 * recognized video embeds become video placeholders, and other iframes become
 * plain links so both survive Readability's content scoring.
 */
function replaceIframesWithLinks(doc, heroVideoKey) {
  var iframes = Array.prototype.slice.call(doc.querySelectorAll(IFRAME_TAG));
  for (var i = 0; i < iframes.length; i++) {
    var iframe = iframes[i];
    if (!iframe.parentNode) continue;

    var rawSrc =
      iframe.getAttribute("src") ||
      iframe.getAttribute("data-src") ||
      iframe.getAttribute("data-runner-src") ||
      iframe.getAttribute("data-lazy-src");
    var src = resolveAbsoluteUrl(rawSrc, doc.baseURI);

    if (!src) {
      iframe.remove();
      continue;
    }

    if (isVideoIframeUrl(src)) {
      if (heroVideoKey && canonicalVideoKey(src, doc.baseURI) === heroVideoKey) {
        removeElementAndEmptyWrapper(iframe);
        continue;
      }

      var title = extractVideoTitle(iframe);
      var placeholder = createVideoPlaceholder(doc, src, "", title, isDirectVideoUrl(src));
      iframe.parentNode.replaceChild(placeholder, iframe);
      continue;
    }

    var link = doc.createElement("a");
    link.setAttribute("href", src);
    link.textContent = "Video";

    iframe.parentNode.replaceChild(link, iframe);
  }
}

/**
 * Extracts images from <noscript> tags. Many sites use this for lazy loading
 * where the actual <img> tag is hidden inside <noscript>.
 */
function processNoScriptImages(doc) {
  var noscripts = doc.querySelectorAll("noscript");
  for (var i = 0; i < noscripts.length; i++) {
    var noscript = noscripts[i];
    var content = noscript.textContent || noscript.innerHTML;
    if (content.includes("<img")) {
      var tempDiv = doc.createElement("div");
      tempDiv.innerHTML = content;
      var imgs = tempDiv.querySelectorAll("img");
      for (var j = 0; j < imgs.length; j++) {
        var img = imgs[j];
        noscript.parentNode.insertBefore(img, noscript);
      }
      noscript.remove();
    }
  }
}

/**
 * Removes "Read More" links that are likely internal and redundant.
 */
function removeReadMoreLinks(doc) {
  var links = doc.querySelectorAll("a");
  for (var i = 0; i < links.length; i++) {
    var a = links[i];
    var text = a.textContent.toLowerCase().trim();
    if (text === "read more" || text === "continue reading" || text === "read more...") {
      var p = a.closest("p");
      if (p && p.textContent.trim() === a.textContent.trim()) {
        p.remove();
      } else {
        a.remove();
      }
    }
  }
}

/**
 * Vox Media's Duet scorecard (the review box on The Verge and its sister
 * sites) is a CSS grid of bare divs: the score sits in an element of its own,
 * apart from the "Verge Score" label that explains it; the price is emitted
 * twice, once for the narrow layout and once for the wide one, with whichever
 * one doesn't apply hidden by CSS; and the retailer links are inline
 * siblings. Flattened to markdown as-is, that reads as a stray number, a
 * doubled price and a single run of concatenated links, so rebuild the box out
 * of plain blocks before extraction. The grid itself can't survive - markdown
 * has no two-column layout to put "The Good" and "The Bad" side by side - so
 * the columns are left to stack as the lists they already are.
 */
function transformScorecards(doc) {
  var cards = doc.querySelectorAll(".duet--article--scorecard");
  for (var i = 0; i < cards.length; i++) {
    mergeScorecardScore(cards[i]);
    removeScorecardResponsiveDuplicates(cards[i]);
    splitScorecardLinkRows(doc, cards[i]);
    unwrapScorecardWrappers(cards[i]);
  }
}

function scorecardLeafText(element) {
  if (element.children.length > 0) return "";
  return element.textContent.replace(/\s+/g, " ").trim();
}

/**
 * Joins the bare score to the label that follows it, so the number arrives as
 * "Verge Score: 8" rather than as a line holding nothing but a digit.
 */
function mergeScorecardScore(card) {
  var elements = Array.prototype.slice.call(card.querySelectorAll("*"));
  for (var i = 0; i < elements.length; i++) {
    var score = elements[i];
    if (!/^\d{1,3}(\.\d+)?$/.test(scorecardLeafText(score))) continue;

    var label = score.nextElementSibling;
    if (!label || !/score/i.test(scorecardLeafText(label))) continue;

    label.textContent = scorecardLeafText(label) + ": " + scorecardLeafText(score);
    score.remove();
    return;
  }
}

/**
 * Drops the layout's hidden twin of a text leaf. Scoped to plain text outside
 * lists, headings and links, so a price repeated for a second breakpoint goes
 * while a retailer link that happens to carry the same price stays.
 */
function removeScorecardResponsiveDuplicates(card) {
  var elements = Array.prototype.slice.call(card.querySelectorAll("*"));
  var seen = {};

  for (var i = 0; i < elements.length; i++) {
    var element = elements[i];
    if (!element.parentNode) continue;
    if (element.closest("ul, ol, a, h1, h2, h3, h4, h5, h6")) continue;

    var text = scorecardLeafText(element);
    if (!text) continue;

    if (seen[text]) {
      element.remove();
    } else {
      seen[text] = true;
    }
  }
}

/**
 * Puts each retailer link in a block of its own. Left as inline siblings they
 * convert to one unbroken line of "[$180 at Amazon](...)[$180 at Google](...)".
 */
function splitScorecardLinkRows(doc, card) {
  var rows = Array.prototype.slice.call(card.querySelectorAll("*"));
  for (var i = 0; i < rows.length; i++) {
    var row = rows[i];
    var links = [];
    for (var j = 0; j < row.children.length; j++) {
      if (row.children[j].tagName === "A") links.push(row.children[j]);
    }

    if (links.length < 2 || links.length !== row.children.length) continue;
    if (row.textContent.replace(/\s+/g, "") === "") continue;

    for (var k = 0; k < links.length; k++) {
      var paragraph = doc.createElement("p");
      row.insertBefore(paragraph, links[k]);
      paragraph.appendChild(links[k]);
    }
  }
}

/**
 * Lifts the card's contents out of its grid wrappers. The product name and
 * price sit in a wrapper of their own that holds little besides a link, which
 * Readability drops as boilerplate along with everything inside it; as direct
 * children of the card they are scored with the rest of the review instead.
 */
function unwrapScorecardWrappers(card) {
  var wrappers = Array.prototype.slice.call(card.querySelectorAll("div"));
  for (var i = wrappers.length - 1; i >= 0; i--) {
    var wrapper = wrappers[i];
    if (!wrapper.parentNode) continue;

    while (wrapper.firstChild) {
      wrapper.parentNode.insertBefore(wrapper.firstChild, wrapper);
    }
    wrapper.remove();
  }
}

function isXkcdUrl(url) {
  var xkcdDomainPattern = /^https?:\/\/(?:www\.)?xkcd\.com/i;
  return xkcdDomainPattern.test(url);
}

function removeFirstH1(doc) {
  var h1 = doc.querySelector("h1");
  if (h1) h1.remove();
}

function normalizeUrl(url, baseURI) {
  try {
    var u = new URL(url, baseURI);
    u.search = "";
    u.hash = "";
    return u.href;
  } catch (e) {
    return url;
  }
}

function getBestSrcFromSrcset(srcset) {
  if (!srcset) return null;
  // Split on ", " rather than any comma: some CDNs (e.g. Wired's image
  // transforms) put literal commas inside the URL itself
  // (".../w_640,c_limit/photo.jpg"), and a bare comma-split shreds those
  // URLs apart. Candidates are conventionally comma+whitespace separated,
  // while in-URL commas are never followed by whitespace.
  var parts = srcset.split(/,\s+/);
  var bestSrc = null;
  var maxVal = -1;

  for (var i = 0; i < parts.length; i++) {
    var part = parts[i].trim();
    if (!part) continue;

    var entry = part.split(/\s+/);
    var url = entry[0];
    if (entry.length === 1) {
      if (!bestSrc) bestSrc = url;
      continue;
    }

    var descriptor = entry[1].toLowerCase();
    var val = parseFloat(descriptor);
    if (isNaN(val)) {
      if (!bestSrc) bestSrc = url;
      continue;
    }

    if (val > maxVal) {
      maxVal = val;
      bestSrc = url;
    }
  }
  return bestSrc;
}

function getBestSrc(node) {
  var srcset = node.getAttribute("srcset") || node.getAttribute("data-srcset");
  if (srcset) {
    var best = getBestSrcFromSrcset(srcset);
    if (best) return best;
  }

  return (
    node.getAttribute("src") ||
    node.getAttribute("data-src") ||
    node.getAttribute("data-runner-src") ||
    node.getAttribute("data-lazy-src") ||
    ""
  );
}

function urlPath(url, baseURI) {
  try {
    return new URL(url, baseURI).pathname;
  } catch (e) {
    return url;
  }
}

var YTIMG_THUMBNAIL_REGEX =
  /^https?:\/\/[\w\-]*\.?ytimg\.com\/vi(?:_webp)?\/([\w\-]{11})\/(?:maxresdefault|hq720|sddefault|hqdefault|mqdefault|default)\.(?:jpg|webp)(?:[?#].*)?$/i;
var IMAGE_EXT_REGEX = /\.(?:jpe?g|png|webp|avif|gif)(?:\.(?:webp|avif))?$/i;
var WP_DIMENSION_SUFFIX_REGEX = /-(?:\d+x\d+|scaled)$/i;
var TRANSFORM_SEGMENT_REGEX =
  /^(?:(?:w|h|c|f|q|dpr|ar|g|t|fl|e|b|bo|r|co|o|x|y|z|s)_[a-z0-9.:-]+(?:,(?:w|h|c|f|q|dpr|ar|g|t|fl|e|b|bo|r|co|o|x|y|z|s)_[a-z0-9.:-]+)*|fit=[^/]+|resize:[^/]+|filters:[^/]+|\d+x\d+(?::\d+x\d+)?)$/i;
var GENERIC_IMAGE_STEMS = {
  image: 1, img: 1, photo: 1, hero: 1, banner: 1, cover: 1, thumb: 1, thumbnail: 1,
  featured: 1, header: 1, default: 1, avatar: 1, logo: 1, icon: 1, picture: 1,
  media: 1, file: 1, asset: 1, placeholder: 1, untitled: 1
};

function getQueryParam(search, name) {
  if (!search) return "";
  var query = search.charAt(0) === "?" ? search.substring(1) : search;
  var pairs = query.split("&");
  for (var i = 0; i < pairs.length; i++) {
    var eq = pairs[i].indexOf("=");
    if (eq === -1) continue;
    if (pairs[i].substring(0, eq) === name) {
      try {
        return decodeURIComponent(pairs[i].substring(eq + 1).replace(/\+/g, " "));
      } catch (e) {
        return pairs[i].substring(eq + 1);
      }
    }
  }
  return "";
}

function unwrapImageProxyUrl(rawUrl, baseURI) {
  var current = resolveAbsoluteUrl(rawUrl, baseURI);
  if (!current) return "";

  for (var depth = 0; depth < 2; depth++) {
    var next = "";
    try {
      var parsed = new URL(current);
      var queryKeys = ["url", "src", "u", "img"];
      for (var k = 0; k < queryKeys.length; k++) {
        var param = getQueryParam(parsed.search, queryKeys[k]);
        if (param && /^https?:\/\//i.test(param)) {
          next = param;
          break;
        }
      }

      if (!next) {
        var host = parsed.hostname.toLowerCase();
        if (/^i[0-3]\.wp\.com$/.test(host) && parsed.pathname.length > 1) {
          next = "https://" + parsed.pathname.replace(/^\/+/, "");
        }
      }

      if (!next) {
        var decodedPath = parsed.pathname;
        try {
          decodedPath = decodeURIComponent(parsed.pathname);
        } catch (e) {}

        var embeddedMatch = decodedPath.match(/\/(https?:\/\/.+)$/i);
        if (embeddedMatch && embeddedMatch[1]) {
          next = embeddedMatch[1];
        } else if (decodedPath.indexOf("/cdn-cgi/image/") === 0) {
          var rest = decodedPath.replace(/^\/cdn-cgi\/image\/[^/]+/, "");
          if (rest) {
            next = parsed.origin + (rest.charAt(0) === "/" ? rest : "/" + rest);
          }
        }
      }
    } catch (e) {
      break;
    }

    if (!next || next === current) break;
    current = resolveAbsoluteUrl(next, baseURI) || next;
  }

  return current;
}

function canonicalImageKey(rawUrl, baseURI) {
  var unwrapped = unwrapImageProxyUrl(rawUrl, baseURI);
  if (!unwrapped) return "";

  var ytMatch = unwrapped.match(YTIMG_THUMBNAIL_REGEX);
  if (ytMatch && ytMatch[1]) {
    return "ytimg:" + ytMatch[1];
  }

  var pathname = urlPath(unwrapped, baseURI);
  if (!pathname) return "";

  try {
    pathname = decodeURIComponent(pathname);
  } catch (e) {}

  pathname = pathname
    .replace(/^\/thumbor\/[^/]+\//i, "/")
    .replace(/\/size\/w\d+\//gi, "/")
    .replace(/\/v2\/resize:[^/]+\//gi, "/")
    .replace(/\/max\/\d+\//gi, "/");

  var segments = pathname.split("/");
  var cleaned = [];
  for (var i = 0; i < segments.length; i++) {
    var seg = segments[i];
    if (!seg) continue;
    if (i < segments.length - 1 && TRANSFORM_SEGMENT_REGEX.test(seg)) {
      continue;
    }
    cleaned.push(seg);
  }

  if (cleaned.length === 0) return "";

  var lastIdx = cleaned.length - 1;
  cleaned[lastIdx] = cleaned[lastIdx]
    .replace(IMAGE_EXT_REGEX, "")
    .replace(WP_DIMENSION_SUFFIX_REGEX, "");

  return cleaned.join("/").toLowerCase();
}

function canonicalImageStem(key) {
  if (!key || key.indexOf("ytimg:") === 0) return "";
  var idx = key.lastIndexOf("/");
  var stem = idx === -1 ? key : key.substring(idx + 1);
  if (stem.length < 6 || GENERIC_IMAGE_STEMS[stem]) return "";
  return stem;
}

function extractSrcsetUrls(srcset) {
  if (!srcset) return [];
  var parts = srcset.split(/,\s+/);
  var urls = [];
  for (var i = 0; i < parts.length; i++) {
    var part = parts[i].trim();
    if (!part) continue;
    var url = part.split(/\s+/)[0];
    if (url) urls.push(url);
  }
  return urls;
}

function collectImageCandidateUrls(img) {
  var candidates = [];
  var attrs = ["src", "data-src", "data-runner-src", "data-lazy-src"];
  for (var i = 0; i < attrs.length; i++) {
    var value = img.getAttribute(attrs[i]);
    if (value) candidates.push(value);
  }

  var srcsetAttrs = ["srcset", "data-srcset"];
  for (var j = 0; j < srcsetAttrs.length; j++) {
    var srcsetUrls = extractSrcsetUrls(img.getAttribute(srcsetAttrs[j]));
    for (var k = 0; k < srcsetUrls.length; k++) {
      candidates.push(srcsetUrls[k]);
    }
  }

  var picture = img.closest("picture");
  if (picture) {
    var sources = picture.querySelectorAll("source");
    for (var s = 0; s < sources.length; s++) {
      for (var m = 0; m < srcsetAttrs.length; m++) {
        var sourceUrls = extractSrcsetUrls(sources[s].getAttribute(srcsetAttrs[m]));
        for (var n = 0; n < sourceUrls.length; n++) {
          candidates.push(sourceUrls[n]);
        }
      }
    }
  }

  return candidates;
}

function hasSubstantialTextBefore(root, targetNode) {
  if (!root || !targetNode) return true;
  var node = nextNodeInTreeOrder(root, root);
  while (node) {
    if (node === targetNode) return false;
    if (node.nodeType === 1) {
      var tag = node.tagName;
      if (tag === "SCRIPT" || tag === "STYLE" || tag === "NOSCRIPT" || tag === "FIGCAPTION") {
        node = nextNodeSkippingSubtree(node, root);
        continue;
      }
    } else if (node.nodeType === 3) {
      if ((node.textContent || "").replace(/\s+/g, "") !== "") {
        return true;
      }
    }
    node = nextNodeInTreeOrder(node, root);
  }
  return false;
}

function removeMatchedHeroImage(img) {
  var figure = img.closest("figure");
  if (figure && figure.querySelectorAll("img").length === 1) {
    removeElementAndEmptyWrapper(figure);
    return;
  }

  var picture = img.closest("picture");
  if (picture && picture.querySelectorAll("img").length === 1) {
    var pictureLink = picture.closest("a");
    if (
      pictureLink &&
      pictureLink.querySelectorAll("img").length === 1 &&
      (pictureLink.textContent || "").replace(/\s+/g, "") === ""
    ) {
      removeElementAndEmptyWrapper(pictureLink);
    } else {
      removeElementAndEmptyWrapper(picture);
    }
    return;
  }

  var parentA = img.closest("a");
  if (
    parentA &&
    parentA.querySelectorAll("img").length === 1 &&
    (parentA.textContent || "").replace(/\s+/g, "") === ""
  ) {
    removeElementAndEmptyWrapper(parentA);
    return;
  }

  removeElementAndEmptyWrapper(img);
}

function removeFirstImageTagByUrl(doc, imageUrl) {
  if (!imageUrl) return;

  var bannerPath = urlPath(imageUrl, doc.baseURI);
  var bannerKey = canonicalImageKey(imageUrl, doc.baseURI);
  var bannerStem = canonicalImageStem(bannerKey);
  var imgs = Array.prototype.slice.call(doc.querySelectorAll("img"));

  for (var i = 0; i < imgs.length; i++) {
    var img = imgs[i];
    if (!img.parentNode) continue;

    var candidates = collectImageCandidateUrls(img);
    var isLeading = !hasSubstantialTextBefore(doc.body, img);
    var matched = false;

    for (var j = 0; j < candidates.length; j++) {
      var candidate = candidates[j];
      if (urlPath(candidate, doc.baseURI) === bannerPath) {
        matched = true;
        break;
      }
      var candidateKey = canonicalImageKey(candidate, doc.baseURI);
      if (bannerKey && candidateKey && candidateKey === bannerKey) {
        matched = true;
        break;
      }
      if (isLeading && bannerStem && canonicalImageStem(candidateKey) === bannerStem) {
        matched = true;
        break;
      }
    }

    if (matched) {
      removeMatchedHeroImage(img);
      break;
    }
  }
}

/**
 * Removes duplicate images that are essentially the same (e.g., responsive variants).
 * It uses normalizeUrl to strip query parameters and hashes for comparison.
 */
function deduplicateImages(doc) {
  var imgs = Array.prototype.slice.call(doc.querySelectorAll("img"));
  var seenUrls = [];

  for (var i = 0; i < imgs.length; i++) {
    var img = imgs[i];
    var src = getBestSrc(img);

    if (!src) continue;

    var normalizedUrl = normalizeUrl(src, doc.baseURI);
    if (seenUrls.indexOf(normalizedUrl) !== -1) {
      var nodeToRemove = img;
      var figure = img.closest("figure");
      var picture = img.closest("picture");
      var parentA = img.closest("a");

      if (figure) {
        nodeToRemove = figure;
      } else if (picture) {
        nodeToRemove = picture;
      } else if (parentA && parentA.querySelectorAll("img").length === 1) {
        // Only remove the anchor if it contains no other images
        nodeToRemove = parentA;
      }

      if (nodeToRemove && nodeToRemove.parentNode) {
        nodeToRemove.remove();
      }
    } else {
      seenUrls.push(normalizedUrl);
    }
  }
}

/**
 * Readability treats any aria-hidden="true" node as invisible and deletes
 * it outright (see its _isProbablyVisible check), but aria-hidden only
 * affects the accessibility tree, never visual rendering. Sites commonly
 * mark a duplicate icon-only link (e.g. an image wrapped in a link) as
 * aria-hidden next to a more descriptive link, for screen readers -
 * content that is fully visible to sighted users. Stripping the attribute
 * before Readability runs avoids losing that visible content, while
 * Readability's separate display/visibility/hidden-attribute checks still
 * catch content that is actually hidden.
 */
function stripAriaHidden(doc) {
  var hiddenNodes = doc.querySelectorAll("[aria-hidden]");
  for (var i = 0; i < hiddenNodes.length; i++) {
    hiddenNodes[i].removeAttribute("aria-hidden");
  }
}

function normalizeHeadingText(text) {
  return (text || "").replace(/\s+/g, " ").trim().toLowerCase();
}

/**
 * True when every node between two sibling headings is empty/whitespace
 * text or a non-media element with no text content (e.g. an empty anchor
 * permalink icon). Used to distinguish a stray duplicate heading from a
 * legitimately repeated section title that has real content in between.
 */
function siblingContentIsInsubstantial(previous, current) {
  if (previous.parentNode !== current.parentNode) return false;

  var node = previous.nextSibling;
  while (node && node !== current) {
    if (node.nodeType === 1) {
      var tagName = node.tagName;
      if (
        tagName === "IMG" || tagName === "IFRAME" || tagName === "VIDEO" ||
        tagName === "AUDIO" || tagName === "TABLE" || tagName === "PICTURE"
      ) {
        return false;
      }
      if (node.textContent && node.textContent.replace(/\s+/g, "") !== "") {
        return false;
      }
    } else if (node.nodeType === 3 && node.textContent.replace(/\s+/g, "") !== "") {
      return false;
    }
    node = node.nextSibling;
  }

  return node === current;
}

/**
 * Collapses a heading that is an immediate sibling duplicate of the
 * previously kept heading (same normalized text, nothing substantial in
 * between). Deliberately scoped to direct siblings only, so legitimately
 * repeated section titles elsewhere in the article (FAQ/digest-style
 * posts) are left untouched.
 */
function dedupeAdjacentHeadings(doc) {
  var headings = Array.prototype.slice.call(
    doc.querySelectorAll("h1, h2, h3, h4, h5, h6")
  );

  var lastKept = null;
  for (var i = 0; i < headings.length; i++) {
    var heading = headings[i];
    if (!heading.parentNode) continue;

    if (lastKept) {
      var headingText = normalizeHeadingText(heading.textContent);
      var lastKeptText = normalizeHeadingText(lastKept.textContent);

      if (
        headingText &&
        headingText === lastKeptText &&
        siblingContentIsInsubstantial(lastKept, heading)
      ) {
        heading.remove();
        continue;
      }
    }

    lastKept = heading;
  }
}


function nextNodeInTreeOrder(node, root) {
  if (node.firstChild) return node.firstChild;
  return nextNodeSkippingSubtree(node, root);
}

function nextNodeSkippingSubtree(node, root) {
  while (node && node !== root) {
    if (node.nextSibling) return node.nextSibling;
    node = node.parentNode;
  }
  return null;
}

var EMPTY_SECTION_MEDIA_TAGS = {
  IMG: 1, VIDEO: 1, AUDIO: 1, TABLE: 1, PICTURE: 1, EMBED: 1, OBJECT: 1, CANVAS: 1
};

function headingLevel(node) {
  if (node.nodeType !== 1 || !/^H[1-6]$/.test(node.tagName)) return 0;
  return parseInt(node.tagName.charAt(1), 10);
}

/**
 * True when nothing but whitespace stands between a heading and the end of its
 * section, media included. A deeper heading (an h3 under an h2) belongs to the
 * section rather than ending it, so it counts as content.
 */
function headingSectionIsEmpty(heading, root) {
  var level = headingLevel(heading);
  var node = nextNodeSkippingSubtree(heading, root);
  while (node) {
    var nodeLevel = headingLevel(node);
    if (nodeLevel > 0) {
      if (nodeLevel <= level) return true;
      return false;
    }

    if (node.nodeType === 3) {
      if (node.textContent.replace(/\s+/g, "") !== "") return false;
    } else if (node.nodeType === 1 && EMPTY_SECTION_MEDIA_TAGS[node.tagName]) {
      return false;
    }

    node = nextNodeInTreeOrder(node, root);
  }

  return true;
}

/**
 * Readability discards link-dense lists but keeps the heading that introduced
 * them, so a page's recirculation blocks ("Most Popular", "Top Stories") can
 * survive the extraction as bare headings with nothing underneath. A heading
 * with no section left to introduce says nothing, so drop it.
 */
function removeEmptyHeadings(doc) {
  var root = doc.body || doc;
  var headings = Array.prototype.slice.call(
    root.querySelectorAll("h1, h2, h3, h4, h5, h6")
  );

  // Walk backwards so an emptied subsection is already gone when the heading
  // above it is checked.
  for (var i = headings.length - 1; i >= 0; i--) {
    if (headingSectionIsEmpty(headings[i], root)) headings[i].remove();
  }
}

/**
 * Turndown ships no table rules, so table/row/cell elements all fall through
 * to the block default and a table arrives in the reader as a run of loose
 * lines. These helpers emit GFM table syntax instead, which the markdown
 * renderer parses with its GFM flavour.
 *
 * A GFM table can only express a flat grid with a single header row, so a
 * table that would lose structure in the conversion (row spans, nested
 * tables, block content inside a cell) is left to the default handling
 * rather than emitted as a broken grid.
 */
var CELL_BLOCK_CONTENT_SELECTOR =
  "table, ul, ol, pre, blockquote, figure, h1, h2, h3, h4, h5, h6";

function tableCellsOf(row) {
  var cells = [];
  var children = row.children;
  for (var i = 0; i < children.length; i++) {
    var tagName = children[i].tagName.toLowerCase();
    if (tagName === "th" || tagName === "td") cells.push(children[i]);
  }
  return cells;
}

function tableRowsOf(table) {
  var rows = Array.prototype.slice.call(table.querySelectorAll("tr"));
  var populatedRows = [];
  for (var i = 0; i < rows.length; i++) {
    if (tableCellsOf(rows[i]).length > 0) populatedRows.push(rows[i]);
  }
  return populatedRows;
}

function cellSpan(cell, attribute) {
  var value = parseInt(cell.getAttribute(attribute), 10);
  return isNaN(value) || value < 1 ? 1 : value;
}

function tableColumnCount(rows) {
  var columnCount = 0;
  for (var i = 0; i < rows.length; i++) {
    var cells = tableCellsOf(rows[i]);
    var rowColumns = 0;
    for (var j = 0; j < cells.length; j++) {
      rowColumns += cellSpan(cells[j], "colspan");
    }
    if (rowColumns > columnCount) columnCount = rowColumns;
  }
  return columnCount;
}

function isConvertibleTable(table) {
  // Table markdown can't be indented into a list item or quote without
  // turning into a code block, so leave those tables alone.
  if (table.querySelector("table") || table.closest("li") || table.closest("blockquote")) {
    return false;
  }

  var rows = tableRowsOf(table);
  if (rows.length < 2) return false;

  for (var i = 0; i < rows.length; i++) {
    var cells = tableCellsOf(rows[i]);
    for (var j = 0; j < cells.length; j++) {
      var cell = cells[j];
      if (cellSpan(cell, "rowspan") > 1) return false;
      if (cell.querySelector(CELL_BLOCK_CONTENT_SELECTOR)) return false;
    }
  }

  return tableColumnCount(rows) > 1;
}

function tableCellMarkdown(turndownService, cell) {
  var markdown;
  try {
    markdown = turndownService.turndown(cell.innerHTML || "");
  } catch (e) {
    markdown = cell.textContent || "";
  }
  return markdown.replace(/\|/g, "\\|").replace(/\s+/g, " ").trim();
}

function cellAlignmentAttribute(cell) {
  var align = (cell.getAttribute("align") || "").toLowerCase();
  if (align) return align;

  var style = (cell.getAttribute("style") || "").toLowerCase();
  var match = style.match(/text-align\s*:\s*(left|center|right)/);
  return match ? match[1] : "";
}

/**
 * Readability strips presentational attributes, "align" among them, before the
 * markdown conversion runs, so carry the column alignment over in a data
 * attribute, which it leaves alone.
 */
function preserveTableAlignment(doc) {
  var cells = doc.querySelectorAll("th, td");
  for (var i = 0; i < cells.length; i++) {
    var align = cellAlignmentAttribute(cells[i]);
    if (align === "left" || align === "center" || align === "right") {
      cells[i].setAttribute("data-twine-align", align);
    }
  }
}

function cellAlignment(cell) {
  var align = (cell.getAttribute("data-twine-align") || "").toLowerCase();
  if (!align) align = cellAlignmentAttribute(cell);

  if (align === "center") return ":---:";
  if (align === "right") return "---:";
  if (align === "left") return ":---";
  return "---";
}

function tableRowMarkdown(turndownService, row, columnCount) {
  var cells = tableCellsOf(row);
  var columns = [];

  for (var i = 0; i < cells.length; i++) {
    columns.push(tableCellMarkdown(turndownService, cells[i]));
    // A column span has no markdown equivalent; pad with empty columns so
    // the cells after it stay under the right headers.
    for (var span = cellSpan(cells[i], "colspan"); span > 1; span--) {
      columns.push("");
    }
  }

  while (columns.length < columnCount) columns.push("");

  return "| " + columns.slice(0, columnCount).join(" | ") + " |";
}

function tableMarkdown(turndownService, table) {
  var rows = tableRowsOf(table);
  var columnCount = tableColumnCount(rows);

  // GFM has no headerless table, so the first row always becomes the header,
  // whether or not the source marked it up as one.
  var headerCells = tableCellsOf(rows[0]);
  var alignments = [];
  for (var i = 0; i < headerCells.length; i++) {
    var alignment = cellAlignment(headerCells[i]);
    for (var span = cellSpan(headerCells[i], "colspan"); span > 0; span--) {
      alignments.push(alignment);
    }
  }
  while (alignments.length < columnCount) alignments.push("---");

  var lines = [tableRowMarkdown(turndownService, rows[0], columnCount)];
  lines.push("| " + alignments.slice(0, columnCount).join(" | ") + " |");
  for (var r = 1; r < rows.length; r++) {
    lines.push(tableRowMarkdown(turndownService, rows[r], columnCount));
  }

  var caption = table.querySelector("caption");
  var captionText = caption ? (caption.textContent || "").replace(/\s+/g, " ").trim() : "";
  var captionLine = captionText ? "**" + captionText + "**\n\n" : "";

  return "\n\n" + captionLine + lines.join("\n") + "\n\n";
}

var PLAIN_TEXT_HTML_TAG_REGEX =
  /<(?:!--|!doctype\b|\/?(?:a|abbr|address|article|aside|audio|b|blockquote|body|br|button|canvas|caption|cite|code|col|colgroup|data|dd|del|details|dfn|div|dl|dt|em|embed|fieldset|figcaption|figure|footer|form|h[1-6]|head|header|hr|html|i|iframe|img|input|ins|kbd|label|legend|li|link|main|map|mark|math|menu|meta|nav|noscript|object|ol|optgroup|option|p|picture|pre|q|rp|rt|ruby|s|samp|script|section|select|small|source|span|strong|style|sub|summary|sup|svg|table|tbody|td|template|textarea|tfoot|th|thead|time|title|tr|track|u|ul|var|video|wbr|twine-iframe)(?:[\s/>]|$))/i;
var PLAIN_TEXT_URL_REGEX = /https?:\/\/[^\s<>"']+/gi;

function escapePlainTextHtml(text) {
  return text
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function trimTrailingUrlPunctuation(rawUrl) {
  var url = rawUrl;
  while (url.length > 0) {
    var last = url.charAt(url.length - 1);
    if (last === "." || last === "," || last === ";" || last === ":" || last === "!" || last === "?") {
      url = url.slice(0, -1);
    } else if (last === ")" || last === "]" || last === "}") {
      var open = last === ")" ? "(" : (last === "]" ? "[" : "{");
      var openCount = 0;
      var closeCount = 0;
      for (var i = 0; i < url.length; i++) {
        var ch = url.charAt(i);
        if (ch === open) openCount++;
        else if (ch === last) closeCount++;
      }
      if (closeCount > openCount) {
        url = url.slice(0, -1);
      } else {
        break;
      }
    } else {
      break;
    }
  }
  return url;
}

function linkifyPlainTextLine(line) {
  var result = "";
  var lastIndex = 0;
  PLAIN_TEXT_URL_REGEX.lastIndex = 0;
  var match;
  while ((match = PLAIN_TEXT_URL_REGEX.exec(line)) !== null) {
    var start = match.index;
    var rawUrl = match[0];
    var cleanUrl = trimTrailingUrlPunctuation(rawUrl);
    if (start > lastIndex) {
      result += escapePlainTextHtml(line.slice(lastIndex, start));
    }
    if (cleanUrl.length > 0) {
      var escapedUrl = escapePlainTextHtml(cleanUrl);
      result += "<a href=\"" + escapedUrl + "\">" + escapedUrl + "</a>";
      if (cleanUrl.length < rawUrl.length) {
        result += escapePlainTextHtml(rawUrl.slice(cleanUrl.length));
      }
    } else {
      result += escapePlainTextHtml(rawUrl);
    }
    lastIndex = start + rawUrl.length;
  }
  if (lastIndex < line.length) {
    result += escapePlainTextHtml(line.slice(lastIndex));
  }
  return result;
}

function plainTextToHtml(text) {
  if (!text) return "";
  var normalized = text.replace(/\r\n?/g, "\n").replace(/^\s+|\s+$/g, "");
  if (!normalized) return "";
  var paragraphs = normalized.split(/\n[ \t]*\n+/);
  var htmlParts = [];
  for (var i = 0; i < paragraphs.length; i++) {
    var lines = paragraphs[i].split("\n");
    var htmlLines = [];
    for (var j = 0; j < lines.length; j++) {
      htmlLines.push(linkifyPlainTextLine(lines[j].replace(/[ \t]+$/g, "")));
    }
    htmlParts.push("<p>" + htmlLines.join("<br>") + "</p>");
  }
  return htmlParts.join("");
}

function getImageCaption(markdown) {
  var captionPattern = /!\[[^\]]*\]\([^\s)]+\s+"([^"]*)"\)/;
  var match = markdown.match(captionPattern);
  if (match && match[1]) {
    return match[1];
  }
  return null;
}

// NOTE: This function returns a Promise, so call it with .then()
function parseReaderContent(link, bannerImage, html) {
  return new Promise(function(resolve, reject) {
      try {
        var safeHtml = neutralizeIframeTags(html);
        var turndownService = new TurndownService({
            headingStyle: 'atx',
            codeBlockStyle: 'fenced'
        });

        if (!PLAIN_TEXT_HTML_TAG_REGEX.test(safeHtml)) {
          var plainMarkdown = trimLeadingMarkdownBreaks(
            turndownService.turndown(plainTextToHtml(html))
          );
          resolve({ content: plainMarkdown, excerpt: null });
          return;
        }

        var parser = new DOMParser();
        var doc = parser.parseFromString(
          "<html><head><base href=\"" + link + "\"></head><body>" + safeHtml + "</body></html>",
          "text/html"
        );

        if (doc.body && doc.body.children.length === 0) {
          var bodyText = doc.body.textContent || "";
          if (/[\r\n]/.test(bodyText)) {
            var bodyMarkdown = trimLeadingMarkdownBreaks(
              turndownService.turndown(plainTextToHtml(bodyText))
            );
            resolve({ content: bodyMarkdown, excerpt: null });
            return;
          }
        }

        turndownService.addRule("image", {
          filter: function(node) {
            return node.nodeName === "IMG" && node.getAttribute("data-twine-video") !== "true";
          },
          replacement: function(content, node) {
            var alt = node.alt || "";
            var src = getBestSrc(node);
            if (!src) return "";
            var title = node.title || "";
            var titlePart = title ? ' "' + title + '"' : "";
            var markdown = "![" + alt + "](" + src + titlePart + ")";

            // Check the whole ancestor chain, not just the direct parent:
            // sites commonly wrap the img in <picture> or a similar tag
            // before the enclosing <a>. Forcing blank lines around the
            // image here would break the "linked-image" rule's
            // surrounding [...](href) brackets.
            if (node.closest("a")) {
              return markdown;
            }
            return "\n\n" + markdown + "\n\n";
          }
        });

        turndownService.addRule("linked-image", {
          filter: function(node) {
            return node.nodeName === "A" && node.querySelector("img:not([data-twine-video])");
          },
          replacement: function(content, node) {
            var href = node.getAttribute("href");
            if (!href) return content;
            return "\n\n[" + content + "](" + href + ")\n\n";
          }
        });

        turndownService.addRule("gfm-table", {
          filter: function(node) {
            return node.nodeName === "TABLE" && isConvertibleTable(node);
          },
          replacement: function(content, node) {
            return tableMarkdown(turndownService, node);
          }
        });

        // Turndown prepends rules with unshift(), so register twine-video last
        // to ensure it runs before image/linked-image rules.
        turndownService.addRule("twine-video", {
          filter: function(node) {
            return node.nodeName === "IMG" && node.getAttribute("data-twine-video") === "true";
          },
          replacement: function(content, node) {
            var src = node.getAttribute("data-twine-video-src");
            if (!src) return "";

            var payload = { src: src };
            var poster = node.getAttribute("data-twine-video-poster");
            var title = node.getAttribute("data-twine-video-title");
            var isDirect = node.getAttribute("data-twine-video-direct") === "true";

            if (poster) payload.poster = poster;
            if (title) payload.title = title;
            if (isDirect) payload.isDirect = true;

            return "\n\n```twine-video\n" + JSON.stringify(payload) + "\n```\n\n";
          }
        });

        if (isXkcdUrl(link)) {
          var markdown = turndownService.turndown(doc.body.innerHTML);
          // The comic itself is shown as the post's banner image, so the
          // hover-text caption is all we need; fall back to the full
          // markdown instead of showing an empty reader page.
          resolve({ content: getImageCaption(markdown) || markdown, excerpt: null });
          return;
        }

        removeFirstH1(doc);
        stripAriaHidden(doc);
        processNoScriptImages(doc);
        preserveTableAlignment(doc);
        transformScorecards(doc);
        removeFirstImageTagByUrl(doc, bannerImage);

        var junkElements = doc.querySelectorAll(JUNK_SELECTORS);
        for(var i=0; i<junkElements.length; i++) {
            junkElements[i].remove();
        }

        removeReadMoreLinks(doc);
        deduplicateImages(doc);
        var heroVideoKey = canonicalVideoKey(link, doc.baseURI);
        replaceIframesWithLinks(doc, heroVideoKey);
        replaceVideosWithPlaceholders(doc, heroVideoKey);
        liftVideosOutOfWrapperDivs(doc);
        dedupeAdjacentHeadings(doc);

        var reader = new Readability(doc, {
            charThreshold: 0,
            keepClasses: false
        });
        var article = reader.parse();

        if (!article) {
            removeLeadingBreaks(doc);
            resolve({ content: trimLeadingMarkdownBreaks(turndownService.turndown(doc.body.innerHTML)), excerpt: "" });
            return;
        }

        // Readability hands back an HTML string, so the post-extraction cleanup
        // runs on a re-parse of it. Iframe tags were already swapped for links
        // before extraction, but neutralize again in case one survived - a real
        // iframe tag crashes HtmlUnit's windowless document.
        var articleDoc = parser.parseFromString(
          "<html><head><base href=\"" + link + "\"></head><body>" +
            neutralizeIframeTags(article.content) +
            "</body></html>",
          "text/html"
        );
        removeEmptyHeadings(articleDoc);
        removeLeadingBreaks(articleDoc);

        var markdownArticle = trimLeadingMarkdownBreaks(turndownService.turndown(articleDoc.body.innerHTML));

        resolve({
          title: article.title,
          content: markdownArticle,
          excerpt: article.excerpt,
          byline: article.byline
        });

      } catch (error) {
        console.error("Reader Error:", error);
        // Never surface error text as article content; fall back to a plain
        // conversion of the original HTML, or nothing if even that fails.
        // Turndown parses string input through the same DOMParser, so this
        // must use the iframe-neutralized HTML too, or it can hit the exact
        // crash it's trying to recover from.
        try {
          resolve({ content: turndownService.turndown(safeHtml || neutralizeIframeTags(html)), excerpt: null });
        } catch (fallbackError) {
          resolve({ content: null, excerpt: null });
        }
      }
  });
}
