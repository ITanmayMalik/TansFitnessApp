// Run with node tools/test-fitness-map.cjs. No packages or network needed.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');
const source = fs.readFileSync('app/src/main/assets/map/fitness-map.js', 'utf8');
function setup(loaded = true) {
  const calls = { geometry: null, points: [], follows: [], cameras: [], fits: [] };
  const events = {};
  const context = {
    window: {},
    mbMap: {
      on: (event, callback) => { events[event] = callback; },
      getSource: () => ({ setData: data => { calls.geometry = data; } }),
      easeTo: camera => calls.cameras.push(camera),
      getZoom: () => 12
    },
    styleLoaded: loaded,
    fitLngLatPoints: (...args) => calls.fits.push(args),
  };
  context.window.oliveSetPoints = data => calls.points.push(data);
  context.window.oliveSetFollow = (...args) => calls.follows.push(args);
  vm.createContext(context);
  vm.runInContext(source, context);
  return {context, calls, events, update: (...args) => context.window.fitnessUpdate(...args)};
}
const plain = value => JSON.parse(JSON.stringify(value));
{
  const {calls, update} = setup();
  update([[10,20,false], [11,21,false], [50,60,true], [51,61,false]], null, false, 0);
  assert.deepEqual(plain(calls.geometry.features[0].geometry.coordinates),
    [[[20,10],[21,11]], [[60,50],[61,51]]], 'Pauses must not join disconnected route segments');
}
{
  const {calls, update} = setup();
  update([], [53,-113,65], true, 0);
  assert.equal(calls.points[0][0].accuracy,65, 'Coarse fixes display their accuracy');
  assert.deepEqual(plain(calls.geometry.features[0].geometry.coordinates), [], 'Preview fixes never become route distance');
}
{
  const {calls, update} = setup();
  update([], null, true, 0);
  update([], [53,-113,5], true, 0);
  assert.equal(calls.cameras.length,1,'The first delayed location must zoom out of the default city');
  assert.deepEqual(plain(calls.cameras[0].center),[-113,53]);
}
{
  const {calls, update} = setup();
  update([[10,20,false],[11,21,false]], null, false, 0);
  update([[10,20,false],[11,21,false]], null, false, 0);
  assert.equal(calls.fits.length,1,'Saved routes fit once, so subsequent updates preserve panning');
}
{
  const {calls, update} = setup();
  update([], [53,-113,5], true, 0);
  update([], [53,-113,5], false, 0);
  assert.equal(calls.follows.at(-1)[0],false,'Turning follow off must release the camera');
  update([], [53,-113,5], true, 1);
  assert.equal(calls.follows.at(-1)[0],true,'Locate must re-enable follow after a drag');
  update([], [53,-113,5], true, 2);
  assert.equal(calls.cameras.length,3,'Locate works even when the coordinates have not changed');
}
{
  const {context, calls, events, update} = setup(false);
  update([[10,20,false],[11,21,false]], null, false, 0);
  assert.equal(calls.geometry,null);
  context.styleLoaded = true;
  events['style.load']();
  assert.equal(calls.geometry.features[0].geometry.coordinates[0].length,2,'Loading must replay queued route data');
}
{
  const {calls, update} = setup();
  update([[10,20,false],[11,21,false]], null, false, 0);
  update([], null, false, 0);
  assert.equal(calls.points.at(-1).length,0);
  assert.deepEqual(plain(calls.geometry.features[0].geometry.coordinates),[],'Clearing removes the old route');
}
const html = fs.readFileSync('app/src/main/assets/map/map.html','utf8');
assert(!html.includes('src="https://'), 'Map scripts must load locally');
assert(html.includes('fitness-map.js'));
console.log('8 map regression checks passed');
