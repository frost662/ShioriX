import { test } from "node:test";
import assert from "node:assert/strict";
import { clusterLines, readingOrder, bubbleBox, wrapText, fitText, looksLikeText, type OcrLine } from "./translateLayout.ts";

const line = (x: number, y: number, w: number, h: number, text: string): OcrLine => ({ x, y, w, h, text });

test("vertical columns of one bubble form one cluster, a far-away bubble does not", () => {
  // Three tall one-character-wide columns side by side, and a separate bubble far below.
  const columns = [line(100, 100, 20, 200, "A"), line(124, 100, 20, 200, "B"), line(148, 100, 20, 200, "C")];
  const far = line(100, 900, 80, 40, "far");
  const groups = clusterLines([...columns, far]);
  assert.equal(groups.length, 2);
  const bubble = groups.find((g) => g.length === 3);
  assert.ok(bubble, "the three columns should be one group");
});

test("vertical text reads right to left, column by column", () => {
  const cluster = [line(100, 100, 20, 120, "second"), line(124, 100, 20, 120, "first"), line(100, 230, 20, 60, "more")];
  assert.equal(readingOrder(cluster), "first second more");
});

test("horizontal text reads top to bottom, then left to right", () => {
  const cluster = [line(200, 10, 100, 20, "right"), line(10, 10, 100, 20, "left"), line(10, 40, 100, 20, "below")];
  assert.equal(readingOrder(cluster), "left right below");
});

test("a tall narrow bubble is widened so the text can run horizontally", () => {
  const box = bubbleBox([line(100, 100, 20, 400, "x")], 1000);
  assert.ok(box.w >= 40, `width ${box.w} should be wider than the original 20`);
  assert.equal(box.h, 400);
  assert.ok(box.x >= 0 && box.x + box.w <= 1000);
});

test("a wide bubble keeps its own box", () => {
  const box = bubbleBox([line(100, 100, 300, 60, "x")], 1000);
  assert.deepEqual(box, { x: 100, y: 100, w: 300, h: 60 });
});

test("wrapText breaks between words and keeps each line within the width", () => {
  const width = (s: string) => s.length * 10;
  const lines = wrapText("the quick brown fox", 100, width);
  assert.deepEqual(lines, ["the quick", "brown fox"]);
  for (const l of lines) assert.ok(width(l) <= 100);
});

test("wrapText splits a word too long for the box by characters", () => {
  const width = (s: string) => s.length * 10;
  const lines = wrapText("supercalifragilistic", 50, width);
  assert.ok(lines.length > 1);
  for (const l of lines) assert.ok(width(l) <= 50);
  assert.equal(lines.join(""), "supercalifragilistic");
});

test("fitText picks a size where the wrapped text fits the box height", () => {
  const measure = (s: string, px: number) => s.length * px * 0.5;
  const { px, lines } = fitText("one two three four five six", 120, 60, measure);
  assert.ok(lines.length * px * 1.2 <= 60);
  assert.ok(px >= 9);
});

test("OCR noise is not treated as text, real words are", () => {
  assert.equal(looksLikeText("|||||"), false);
  assert.equal(looksLikeText("lllll"), false);
  assert.equal(looksLikeText("!?"), false);
  assert.equal(looksLikeText("x"), false);
  assert.equal(looksLikeText("12:30 - 45%"), false);
  assert.equal(looksLikeText("kxzt qwrp"), false);
  assert.equal(looksLikeText("Hello there"), true);
  assert.equal(looksLikeText("Go!"), true);
  assert.equal(looksLikeText("こんにちは"), true);
  assert.equal(looksLikeText("はい！"), true);
});
