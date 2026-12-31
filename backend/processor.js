/**
 * Pure seismic processing logic shared by the 24/7 backend worker and unit tests.
 */

export function haversineKm(lat1, lon1, lat2, lon2) {
  const R = 6371.0;
  const toRad = (deg) => (deg * Math.PI) / 180;
  const dLat = toRad(lat2 - lat1);
  const dLon = toRad(lon2 - lon1);
  const a =
    Math.sin(dLat / 2) ** 2 +
    Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLon / 2) ** 2;
  return R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

export function isInsideIndonesia(lat, lon) {
  return lat >= -11.5 && lat <= 6.8 && lon >= 94.5 && lon <= 141.5;
}

export function parseBmkgEvent(dto) {
  if (!dto) return null;
  const mag = parseFloat(String(dto.Magnitude ?? "").replace(",", "."));
  if (!Number.isFinite(mag) || mag < 0 || mag > 10.5) return null;

  let lat = NaN;
  let lon = NaN;
  if (typeof dto.Coordinates === "string" && dto.Coordinates.includes(",")) {
    const [la, lo] = dto.Coordinates.split(",").map((s) => parseFloat(s.trim()));
    lat = la;
    lon = lo;
  }
  if (!Number.isFinite(lat) || !Number.isFinite(lon)) return null;

  const depthKm = Math.max(
    0,
    Math.min(1000, parseFloat(String(dto.Kedalaman ?? "10").replace(/km/i, "").trim()) || 10)
  );
  const timeMs = Date.parse(dto.DateTime ?? "");
  if (!Number.isFinite(timeMs) || timeMs <= 0) return null;

  const potensi = String(dto.Potensi ?? "").toLowerCase();
  let tsunamiStatus = "UNKNOWN";
  if (potensi.includes("tidak berpotensi tsunami")) tsunamiStatus = "NONE";
  else if (potensi.includes("berpotensi tsunami") || potensi.includes("peringatan dini tsunami"))
    tsunamiStatus = "AVAILABLE";

  return {
    source: "BMKG",
    externalId: `bmkg_${Math.floor(timeMs / 1000)}_${Math.round(mag * 10)}`,
    magnitude: mag,
    latitude: lat,
    longitude: lon,
    depthKm,
    locationName: String(dto.Wilayah ?? "Wilayah Indonesia").slice(0, 300),
    eventTimeMs: timeMs,
    tsunamiStatus,
    tsunamiMessage: dto.Potensi ? String(dto.Potensi).slice(0, 300) : null,
    feltReport: dto.Dirasakan && dto.Dirasakan !== "-" ? String(dto.Dirasakan).slice(0, 300) : null,
    shakemapUrl: dto.Shakemap
      ? `https://data.bmkg.go.id/DataMKG/TEWS/${dto.Shakemap}`
      : null,
  };
}

export function parseUsgsEvent(feature) {
  const props = feature?.properties;
  const coords = feature?.geometry?.coordinates;
  if (!props || !Array.isArray(coords) || coords.length < 2) return null;

  const [lon, lat, rawDepth = 10] = coords;
  const mag = Number(props.mag);
  const timeMs = Number(props.time);
  if (!Number.isFinite(mag) || !Number.isFinite(lat) || !Number.isFinite(lon) || !Number.isFinite(timeMs))
    return null;

  return {
    source: "USGS",
    externalId: `usgs_${feature.id ?? timeMs}`,
    magnitude: mag,
    latitude: lat,
    longitude: lon,
    depthKm: Math.max(0, Math.min(1000, Number(rawDepth) || 10)),
    locationName: String(props.place ?? "Indonesia Region").slice(0, 300),
    eventTimeMs: timeMs,
    tsunamiStatus: props.tsunami === 1 ? "AVAILABLE" : "UNKNOWN",
    tsunamiMessage:
      props.tsunami === 1
        ? "Informasi potensi tsunami tersedia di feed resmi USGS."
        : "Belum ada konfirmasi tsunami resmi BMKG.",
    feltReport: props.felt > 0 ? `${props.felt} laporan terasa (USGS DYFI)` : null,
    shakemapUrl: null,
  };
}

export function isSameEarthquake(a, b) {
  if (a.externalId === b.externalId) return true;
  if (Math.abs(a.eventTimeMs - b.eventTimeMs) > 120_000) return false;
  if (haversineKm(a.latitude, a.longitude, b.latitude, b.longitude) > 110) return false;
  if (Math.abs(a.magnitude - b.magnitude) > 0.5) return false;
  return Math.abs(a.depthKm - b.depthKm) <= 50;
}

export function calculateRiskLevel({
  magnitude,
  depthKm,
  distanceKm = null,
  inIndonesia = true,
  tsunamiStatus = "UNKNOWN",
}) {
  if (tsunamiStatus === "AVAILABLE" && inIndonesia) return 3;
  const shallow = depthKm <= 70;
  if (
    (magnitude >= 7.0 && (inIndonesia || (distanceKm ?? 9999) <= 600)) ||
    (distanceKm !== null && distanceKm <= 250 && magnitude >= 6.2 && shallow) ||
    (distanceKm !== null && distanceKm <= 100 && magnitude >= 5.5 && shallow)
  ) {
    return 3;
  }
  if (
    (magnitude >= 6.0 && inIndonesia && shallow) ||
    (distanceKm !== null && distanceKm <= 350 && magnitude >= 5.0) ||
    (distanceKm !== null && distanceKm <= 180 && magnitude >= 4.5 && shallow)
  ) {
    return 2;
  }
  if (
    (magnitude >= 4.5 && inIndonesia && shallow) ||
    (distanceKm !== null && distanceKm <= 550 && magnitude >= 4.2)
  ) {
    return 1;
  }
  return 0;
}

export function shouldNotifyUpdate(prev, next) {
  return (
    Math.abs(next.magnitude - prev.magnitude) >= 0.3 ||
    Math.abs(next.depthKm - prev.depthKm) >= 25 ||
    (prev.tsunamiStatus !== "AVAILABLE" && next.tsunamiStatus === "AVAILABLE")
  );
}

export function mergeSeismicEvents(rawEvents) {
  const ordered = [...rawEvents].sort((a, b) => {
    if (a.source === "BMKG" && b.source !== "BMKG") return -1;
    if (a.source !== "BMKG" && b.source === "BMKG") return 1;
    return b.eventTimeMs - a.eventTimeMs;
  });

  const buckets = [];
  let duplicates = 0;

  for (const ev of ordered) {
    const bucket = buckets.find((grp) => grp.some((existing) => isSameEarthquake(existing, ev)));
    if (bucket) {
      duplicates++;
      bucket.push(ev);
    } else {
      buckets.push([ev]);
    }
  }

  const events = buckets.map((grp) => {
    const bmkg = grp.find((e) => e.source === "BMKG");
    const usgs = grp.find((e) => e.source === "USGS");
    const primary = bmkg ?? usgs ?? grp[0];
    const sources = [];
    if (bmkg) sources.push("BMKG");
    if (usgs) sources.push("USGS");
    const inIndonesia = isInsideIndonesia(primary.latitude, primary.longitude);
    const tsunamiStatus =
      bmkg?.tsunamiStatus === "AVAILABLE" || usgs?.tsunamiStatus === "AVAILABLE"
        ? "AVAILABLE"
        : bmkg?.tsunamiStatus === "NONE"
        ? "NONE"
        : primary.tsunamiStatus;

    return {
      ...primary,
      id: (bmkg ?? primary).externalId,
      sources,
      inIndonesia,
      tsunamiStatus,
      riskLevel: calculateRiskLevel({
        magnitude: primary.magnitude,
        depthKm: primary.depthKm,
        inIndonesia,
        tsunamiStatus,
      }),
      bmkgRefId: bmkg?.externalId ?? null,
      usgsRefId: usgs?.externalId ?? null,
    };
  });

  return { events: events.sort((a, b) => b.eventTimeMs - a.eventTimeMs), duplicates };
}
