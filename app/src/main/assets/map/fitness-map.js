// Fitness adapter for OliveBranch's bundled map. Coarse previews never enter recorded routes.
let fitnessPending = null;
let fitnessFollow = null;
let fitnessRecenter = null;
let fitnessFitted = false;
let fitnessHadPosition = false;
let fitnessLastCentered = null;
let fitnessGestureBound = false;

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

  window.oliveSetPoints(current ? [{
    uid: 'fitness-self', name: 'Your position', label: 'Your position',
    latitude: current[0], longitude: current[1], accuracy: position?.[2],
    own: true, blue: true, live: true, trail: []
  }] : [], false, true);

  const source = mbMap.getSource('olive-route-source');
  if (source) source.setData(fitnessRouteGeometry(route));

  if (following && current) {
    const recenterTriggered = firstPosition || fitnessRecenter !== recenter || fitnessFollow !== true;
    if (recenterTriggered) {
      window.oliveSetFollow(true, 'fitness-self', false);
      mbMap.easeTo({
        center: [current[1], current[0]],
        zoom: Math.max(15.5, mbMap.getZoom()),
        duration: 350
      });
      fitnessLastCentered = [current[0], current[1]];
    } else {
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
    if (fitnessFollow !== false) {
      window.oliveSetFollow(false, 'fitness-self', false);
    }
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
