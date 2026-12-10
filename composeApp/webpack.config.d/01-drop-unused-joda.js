// Kotlin/Wasm emits a dead top-level `import * as ... from '@js-joda/core'` when
// `kotlinx-datetime` sits on the transitive classpath (via Material3 / Ktor), even
// when 100% of kotlinx-datetime calls are dead-code eliminated.
// Guarded by a build.gradle.kts check ensuring zero runtime calls reference js-joda.
config.resolve = config.resolve || {};
config.resolve.alias = Object.assign({}, config.resolve.alias, {
    '@js-joda/core': false,
});
