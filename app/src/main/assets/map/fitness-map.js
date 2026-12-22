// Fitness adapter for OliveBranch's bundled map. Coarse previews never enter recorded routes.
let fitnessPending = null;
let fitnessFollow = null;
let fitnessRecenter = null;
let fitnessAlwaysCenter = false;
let fitnessFitted = false;
let fitnessHadPosition = false;
let fitnessLastCentered = null;
let fitnessZoomListenerBound = false;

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

function fitnessSnapToCenter(lat, lon, smooth) {
  if (!mbMap) return;
  const targetZoom = Math.max(15.5, mbMap.getZoom());
  if (smooth) {
    mbMap.easeTo({ center: [lon, lat], zoom: targetZoom, duration: 350 });
  } else {
    mbMap.jumpTo({ center: [lon, lat] });
  }
  fitnessLastCentered = [lat, lon];
}

function fitnessBindAlwaysCenterZoom() {
  if (!mbMap || fitnessZoomListenerBound) return;
  fitnessZoomListenerBound = true;
  mbMap.on('zoomend', function() {
    if (fitnessAlwaysCenter && fitnessLastCentered) {
      mbMap.jumpTo({ center: [fitnessLastCentered[1], fitnessLastCentered[0]] });
    }
  });
}

window.fitnessUpdate = function(route, position, following, recenter, alwaysCenter) {
  fitnessPending = [route, position, following, recenter, !!alwaysCenter];
  if (!mbMap || !styleLoaded) return;
  fitnessBindAlwaysCenterZoom();
  const lockCenter = !!alwaysCenter;
  const current = position || route[route.length - 1];
  const firstPosition = !!current && !fitnessHadPosition;
  fitnessHadPosition = !!current;
  fitnessAlwaysCenter = lockCenter;

  // When location permission is granted, keep the user locked dead-center while allowing pinch-to-zoom.
  if (lockCenter && current) {
    mbMap.dragPan.disable();
  } else {
    mbMap.dragPan.enable();
  }

  window.oliveSetPoints(current ? [{
    uid: 'fitness-self', name: 'Your position', label: 'Your position',
    latitude: current[0], longitude: current[1], accuracy: position?.[2],
    own: true, blue: true, live: true, trail: []
  }] : [], false, true);

  const source = mbMap.getSource('olive-route-source');
  if (source) source.setData(fitnessRouteGeometry(route));

  if (lockCenter && current) {
    window.oliveSetFollow(true, 'fitness-self', false);
    const moved = !fitnessLastCentered
      ? Infinity
      : haversineMeters(fitnessLastCentered[0], fitnessLastCentered[1], current[0], current[1]);
    if (firstPosition || fitnessRecenter !== recenter || moved > 2) {
      fitnessSnapToCenter(current[0], current[1], firstPosition || fitnessRecenter !== recenter || moved > 8);
    } else {
      const c = mbMap.getCenter();
      if (haversineMeters(c.lat, c.lng, current[0], current[1]) > 1.5) {
        mbMap.jumpTo({ center: [current[1], current[0]] });
      }
    }
    fitnessFollow = true;
    fitnessRecenter = recenter;
  } else {
    if (fitnessFollow !== following || fitnessRecenter !== recenter || firstPosition) {
      window.oliveSetFollow(following, 'fitness-self', false);
      if (following && current) {
        fitnessSnapToCenter(current[0], current[1], true);
      }
      fitnessFollow = following;
      fitnessRecenter = recenter;
    }
    if (!following && !fitnessFitted && (route.length || current)) {
      fitLngLatPoints(route.length ? route.map(p => [p[1], p[0]]) : [[current[1], current[0]]], 16, 36);
      fitnessFitted = true;
    }
  }
  if (!route.length && !current) {
    fitnessFitted = false;
    fitnessLastCentered = null;
  }
};

if (mbMap) mbMap.on('style.load', function() {
  fitnessFitted = false;
  fitnessFollow = null;
  fitnessBindAlwaysCenterZoom();
  if (fitnessPending) window.fitnessUpdate(...fitnessPending);
});
