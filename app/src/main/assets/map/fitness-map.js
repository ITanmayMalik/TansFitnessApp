// Fitness adapter for OliveBranch's bundled map. Coarse previews never enter recorded routes.
let fitnessPending = null;
let fitnessFollow = null;
let fitnessRecenter = null;
let fitnessFitted = false;
let fitnessHadPosition = false;
let fitnessLastCentered = null;
let fitnessGestureBound = false;
let fitnessRoute = [];
let fitnessLiveAt = 0;
let fitnessEaseUntil = 0;
let fitnessGlide = 0;
let fitnessDrawnAt = 0;
let fitnessAccuracy = null;
const FITNESS_TICK_MS = 100;

// The app sends only new route points; `from` is where they start.
window.fitnessSync = function(from, added, position, following, recenter) {
  fitnessRoute = fitnessRoute.slice(0, from).concat(added);
  window.fitnessUpdate(fitnessRoute, position, following, recenter);
};

// Called ten times a second. The dot glides across each step so it never looks like it is hopping.
window.fitnessMove = function(lat, lon, accuracy, bearing) {
  const marker = markers['fitness-self'];
  if (!mbMap || !styleLoaded || !marker) return;
  const now = performance.now();
  fitnessLiveAt = now;
  if (markerAnimations['fitness-self']) {
    cancelAnimationFrame(markerAnimations['fitness-self']);
    delete markerAnimations['fitness-self'];
  }
  if (fitnessGlide) cancelAnimationFrame(fitnessGlide);
  const start = marker._mb.getLngLat();
  const far = haversineMeters(start.lat, start.lng, lat, lon) > 200;
  function frame(at) {
    const k = far ? 1 : Math.min(1, Math.max(0, (at - now) / FITNESS_TICK_MS));
    // A 120 Hz screen gains nothing from redrawing the whole map on every refresh, so use every second one.
    if (k < 1 && at - fitnessDrawnAt < 10) {
      fitnessGlide = requestAnimationFrame(frame);
      return;
    }
    fitnessDrawnAt = at;
    const here = [start.lng + (lon - start.lng) * k, start.lat + (lat - start.lat) * k];
    marker._mb.setLngLat(here);
    markerCoords['fitness-self'] = { lat: here[1], lng: here[0] };
    // Leave the camera alone while a pinch or a recenter is still moving it.
    if (fitnessFollow === true && at > fitnessEaseUntil && !mbMap.isZooming() && !mbMap.isRotating()) {
      const c = mbMap.getCenter();
      if (haversineMeters(c.lat, c.lng, here[1], here[0]) > 0.05) mbMap.jumpTo({ center: here });
    }
    fitnessGlide = k < 1 ? requestAnimationFrame(frame) : 0;
  }
  fitnessGlide = requestAnimationFrame(frame);

  if (userHeadingDeg !== bearing) {
    userHeadingDeg = Number.isFinite(bearing) ? bearing : null;
    updateOwnHeadingCones();
  }
  const a = fitnessAccuracy;
  if (!a || now - a.at > 500 && (Math.abs(a.m - accuracy) > 0.5 || haversineMeters(a.lat, a.lon, lat, lon) > 1)) {
    fitnessAccuracy = { at: now, m: accuracy, lat: lat, lon: lon };
    mbMap.getSource('olive-accuracy-source')?.setData(
      buildAccuracyGeoJson({ latitude: lat, longitude: lon, accuracy: accuracy, blue: true }));
  }
};

// True once every tile in view has been painted, not just downloaded.
window.fitnessDrawn = () => !!mbMap && styleLoaded && mbMap.loaded() && mbMap.areTilesLoaded();

function fitnessRouteGeometry(route) {
  const segments = [];
  route.forEach(point => {
    if (!segments.length || point[2]) segments.push([]);
    segments[segments.length - 1].push([point[1], point[0]]);
  });
  return {
    type: 'FeatureCollection',
    features: [{
      type: 'Feature', properties: {},
      geometry: { type: 'MultiLineString', coordinates: segments.filter(line => line.length > 1) }
    }]
  };
}

function fitnessBindGestures() {
  if (!mbMap || fitnessGestureBound) return;
  fitnessGestureBound = true;
  const stopFollow = function(ev) {
    if (ev && ev.originalEvent) {
      fitnessFollow = false;
    }
  };
  mbMap.on('dragstart', stopFollow);
  mbMap.on('rotatestart', stopFollow);
}

window.fitnessUpdate = function(route, position, following, recenter) {
  fitnessPending = [route, position, following, recenter];
  if (!mbMap || !styleLoaded) return;
  fitnessBindGestures();
  mbMap.dragPan.enable();

  const current = position || route[route.length - 1];
  const firstPosition = !!current && !fitnessHadPosition;
  fitnessHadPosition = !!current;

  // While live updates are flowing they own the dot; this only creates or removes it.
  const live = !!current && !!markers['fitness-self'] && performance.now() - fitnessLiveAt < 1500;
  if (!live) window.oliveSetPoints(current ? [{
    uid: 'fitness-self', name: 'Your position', label: 'Your position',
    latitude: current[0], longitude: current[1], accuracy: position?.[2],
    own: true, blue: true, live: true, trail: []
  }] : [], false, true);

  const source = mbMap.getSource('olive-route-source');
  if (source) source.setData(fitnessRouteGeometry(route));

  if (following && current) {
    const recenterTriggered = firstPosition || fitnessRecenter !== recenter || fitnessFollow !== true;
    if (recenterTriggered) {
      fitnessEaseUntil = performance.now() + 380;
      mbMap.easeTo({
        center: [current[1], current[0]],
        zoom: Math.max(15.5, mbMap.getZoom()),
        duration: 350
      });
      fitnessLastCentered = [current[0], current[1]];
    } else if (!live) {
      const moved = !fitnessLastCentered
        ? Infinity
        : haversineMeters(fitnessLastCentered[0], fitnessLastCentered[1], current[0], current[1]);
      if (moved > 1.5) {
        if (moved > 8) {
          mbMap.easeTo({ center: [current[1], current[0]], duration: 300 });
        } else {
          mbMap.jumpTo({ center: [current[1], current[0]] });
        }
        fitnessLastCentered = [current[0], current[1]];
      }
    }
  } else {
    if (!fitnessFitted && !firstPosition && !hasInitialCenter && route.length) {
      fitLngLatPoints(route.map(p => [p[1], p[0]]), 16, 36);
      fitnessFitted = true;
    }
  }

  fitnessFollow = !!following;
  fitnessRecenter = recenter;

  if (!route.length && !current) {
    fitnessFitted = false;
    fitnessLastCentered = null;
  }
};

if (mbMap) mbMap.on('style.load', function() {
  fitnessFitted = false;
  fitnessFollow = null;
  fitnessBindGestures();
  if (fitnessPending) window.fitnessUpdate(...fitnessPending);
});
