// Registry for authorised indexer providers. Existing Torznab integration is unchanged.
export function createAdapterRegistry() {
  const providers = new Map();
  return Object.freeze({
    register(type, factory) {
      if (typeof type !== 'string' || !/^[a-z][a-z0-9-]{0,31}$/.test(type))
        throw new TypeError('Invalid adapter type');
      if (typeof factory !== 'function' || providers.has(type))
        throw new TypeError('Invalid or duplicate adapter factory');
      providers.set(type, factory);
    },
    create(config, fetcher = fetch) {
      if (!config || config.enabled === false) return null;
      const factory = providers.get(config.type ?? 'torznab');
      if (!factory) throw new Error('Unsupported adapter type');
      const adapter = factory(config, fetcher);
      if (!adapter || typeof adapter.search !== 'function')
        throw new TypeError('Adapter must implement search');
      return adapter;
    },
    types() { return [...providers.keys()]; }
  });
}
