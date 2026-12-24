import {test} from 'node:test';
import assert from 'node:assert/strict';
import {createAdapterRegistry} from './registry.js';

test('registers and constructs an adapter with injected fetch', () => {
  const registry = createAdapterRegistry();
  const fetcher = async () => { throw new Error('Unexpected network request'); };
  registry.register('json', (config, fetch) => {
    assert.equal(fetch, fetcher);
    return {search: async () => [config.name]};
  });
  assert.deepEqual(registry.types(), ['json']);
  return registry.create({type:'json', name:'fixture'}, fetcher).search()
    .then(result => assert.deepEqual(result, ['fixture']));
});

test('disabled providers are skipped', () => {
  assert.equal(createAdapterRegistry().create({enabled:false}), null);
});

test('rejects duplicate and invalid registrations', () => {
  const registry = createAdapterRegistry();
  registry.register('json', () => ({search: async () => []}));
  assert.throws(() => registry.register('json', () => ({})), TypeError);
  assert.throws(() => registry.register('../invalid', () => ({})), TypeError);
  assert.throws(() => registry.register('rss', null), TypeError);
});

test('rejects unsupported providers and malformed adapters', () => {
  const registry = createAdapterRegistry();
  assert.throws(() => registry.create({type:'unknown'}));
  registry.register('json', () => ({}));
  assert.throws(() => registry.create({type:'json'}), TypeError);
});
