import { test } from "node:test";
import assert from "node:assert/strict";
import { openingTab, orderTabs } from "./libraryTabs.ts";

test("unplaced folders go ahead of Downloaded", () => {
  assert.deepEqual(orderTabs([], ["1", "2"]), ["library", "1", "2", "downloaded"]);
  assert.deepEqual(orderTabs(["library", "a", "downloaded"], ["m"]), ["library", "m", "downloaded"]);
});

test("a saved order is kept", () => {
  assert.deepEqual(orderTabs(["downloaded", "2", "library", "1"], ["1", "2"]), ["downloaded", "2", "library", "1"]);
});

test("the library opens on the section's default, never on a hidden tab", () => {
  assert.equal(openingTab(["library", "1", "2"], { ANIME: "2" }, "ANIME", "1"), "2");
  assert.equal(openingTab(["1", "2"], {}, "MANGA", null), "1");
  assert.equal(openingTab(["1", "2"], { MANGA: "library" }, "MANGA", "2"), "2");
});
