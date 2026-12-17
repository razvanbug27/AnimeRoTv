'use strict';
// Run the same allowlist and catalog parser that the web and TV views use.
const assert = require('node:assert/strict');
const fs = require('node:fs');
const html = fs.readFileSync('public/index.html', 'utf8');
const read = (from, to) => {
  const start = html.indexOf('function ' + from + '(');
  const end = html.indexOf('function ' + to + '(', start);
  assert.ok(start >= 0 && end > start, 'Missing ' + from);
  return html.slice(start, end);
};
const {atvValidEmbed, atvEmbedData} = new Function(
  read('atvSafeURL', 'atvSourceLabel') + read('atvValidEmbed', 'atvCount') +
  'return {atvValidEmbed, atvEmbedData};'
)();
const catalog = JSON.parse(fs.readFileSync('public/anime.json', 'utf8'));
const items = catalog.filter(a => a.id === 223);
assert.equal(items.length, 1);
const {numbers, entries} = atvEmbedData(items[0], catalog);
assert.equal(numbers.length, 153);
assert.equal(entries.length, 153);
for (let n = 1; n <= 153; n++) {
  const entry = entries[n - 1];
  assert.equal(entry.number, n);
  assert.equal(entry.season, 1);
  assert.equal(entry.language, 'ro');
  assert.equal(entry.label, 'BingeAPI');
  const url = new URL(entry.url);
  const file = '/subtitles/12609/season-1/ep' + String(n).padStart(2, '0') + '-ro-plain.srt';
  assert.equal(url.origin + url.pathname, 'https://bingeapi.st/embed/tv/12609/1/' + n);
  assert.equal(url.searchParams.get('sub_url'), 'https://anime-ro-tv.web.app' + file);
  assert.equal(url.searchParams.get('sub_label'), 'Română [AnimeRoTv]');
  assert.equal(url.searchParams.get('sub_lang'), 'rum');
  assert.equal(url.searchParams.get('sub_os'), '1');
  assert.ok(fs.statSync('public' + file).size > 0);
}
const first = entries[0].url;
for (const bad of [
  first.replace('ep01-', 'ep02-'), first.replace('/1/1?', '/2/1?'),
  first.replace('anime-ro-tv.web.app', 'wrong.example'), first + '&sub_url=other',
  first.replace('bingeapi.st', 'bingeapi.st.example'), first + '#extra',
  first.replace('/1/1?', '/1/154?').replace('ep01-', 'ep154-')
]) assert.equal(atvValidEmbed(bad), null);
console.log('Verified all 153 Dragon Ball BingeAPI entries against the player allowlist and staged SRTs');
