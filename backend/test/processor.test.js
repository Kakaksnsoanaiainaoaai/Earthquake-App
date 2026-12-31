import test from "node:test";
import assert from "node:assert/strict";
import {
  parseBmkgEvent,
  parseUsgsEvent,
  haversineKm,
  calculateRiskLevel,
  mergeSeismicEvents,
  shouldNotifyUpdate,
} from "../processor.js";

test("parseBmkgEvent parses valid event", () => {
  const ev = parseBmkgEvent({
    DateTime: "2026-12-30T07:00:00+00:00",
    Coordinates: "-7.45,107.12",
    Magnitude: "5.8",
    Kedalaman: "12 km",
    Wilayah: "120 km Barat Daya Garut",
    Potensi: "Tidak berpotensi tsunami",
    Shakemap: "20261230.mmi.jpg",
  });
  assert.equal(ev.source, "BMKG");
  assert.equal(ev.magnitude, 5.8);
  assert.equal(ev.tsunamiStatus, "NONE");
});

test("mergeSeismicEvents merges matching BMKG and USGS", () => {
  const base = Date.now() - 60_000;
  const bmkg = { ...parseBmkgEvent({
    DateTime: "2026-12-30T07:00:00+00:00",
    Coordinates: "-7.45,107.12",
    Magnitude: "6.2",
    Kedalaman: "10 km",
    Wilayah: "Selatan Jawa",
  }), eventTimeMs: base };

  const usgs = parseUsgsEvent({
    id: "us7000abc",
    properties: { mag: 6.1, place: "South of Java", time: base + 20_000, tsunami: 0 },
    geometry: { coordinates: [107.2, -7.48, 15] },
  });

  const result = mergeSeismicEvents([bmkg, usgs]);
  assert.equal(result.events.length, 1);
  assert.equal(result.duplicates, 1);
  assert.deepEqual(result.events[0].sources, ["BMKG", "USGS"]);
});

test("haversineKm Jakarta to Bandung is ~116 km", () => {
  const km = haversineKm(-6.2088, 106.8456, -6.9175, 107.6191);
  assert.ok(km > 105 && km < 130);
});

test("risk level and significant update filtering", () => {
  assert.equal(calculateRiskLevel({ magnitude: 6.0, depthKm: 20, tsunamiStatus: "AVAILABLE" }), 3);
  assert.equal(shouldNotifyUpdate({ magnitude: 6.7, depthKm: 10, tsunamiStatus: "NONE" }, { magnitude: 6.8, depthKm: 12, tsunamiStatus: "NONE" }), false);
  assert.equal(shouldNotifyUpdate({ magnitude: 6.5, depthKm: 10, tsunamiStatus: "NONE" }, { magnitude: 6.9, depthKm: 10, tsunamiStatus: "NONE" }), true);
});
