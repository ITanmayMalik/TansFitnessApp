// Fitness adapter for OliveBranch's bundled map. Coarse previews never enter recorded routes.
let fitnessPending = null;
let fitnessFollow = null;
let fitnessRecenter = null;
let fitnessFitted = false;
let fitnessHadPosition = false;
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
window.fitnessUpdate = function(route, position, following, recenter) {
  fitnessPending = [route, position, following, recenter];
  if (!mbMap || !styleLoaded) return;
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
  if (fitnessFollow !== following || fitnessRecenter !== recenter || firstPosition) {
    window.oliveSetFollow(following, 'fitness-self', false);
    if (following && current) {
      mbMap.easeTo({ center: [current[1], current[0]], zoom: Math.max(15.5, mbMap.getZoom()), duration: 450 });
    }
    fitnessFollow = following;
    fitnessRecenter = recenter;
  }
  if (!following && !fitnessFitted && (route.length || current)) {
    fitLngLatPoints(route.length ? route.map(p => [p[1], p[0]]) : [[current[1], current[0]]], 16, 36);
    fitnessFitted = true;
  }
  if (!route.length && !current) fitnessFitted = false;
};
if (mbMap) mbMap.on('style.load', function() {
  fitnessFitted = false;
  fitnessFollow = null;
  if (fitnessPending) window.fitnessUpdate(...fitnessPending);
});
