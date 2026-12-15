// Checks a Teams app folder (manifest.json + icons) against Microsoft's published manifest
// JSON schema (shipped in the @microsoft/app-manifest npm package) and Teams' icon rules.
// Usage: node validate.mjs <folder>   (needs: npm i --no-save ajv ajv-formats @microsoft/app-manifest)
import fs from 'node:fs';
import path from 'node:path';
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url);
const Ajv = require('ajv').default ?? require('ajv');
const addFormats = require('ajv-formats').default ?? require('ajv-formats');

const dir = process.argv[2] ?? '.';
const manifest = JSON.parse(fs.readFileSync(path.join(dir, 'manifest.json'), 'utf8'));
const pkgDir = path.dirname(require.resolve('@microsoft/app-manifest/package.json'));
const schemaFile = path.join(pkgDir, 'build/json-schemas/teams', `v${manifest.manifestVersion}`, 'MicrosoftTeams.schema.json');
const schema = JSON.parse(fs.readFileSync(schemaFile, 'utf8'));
delete schema.$schema;
const ajv = new Ajv({ allErrors: true, strict: false });
addFormats(ajv);
const ok = ajv.validate(schema, manifest);
const problems = ok ? [] : ajv.errors.map((e) => `${e.instancePath || '/'} ${e.message} ${JSON.stringify(e.params)}`);

// PNG size from the IHDR chunk.
const size = (f) => { const b = fs.readFileSync(path.join(dir, f)); return [b.readUInt32BE(16), b.readUInt32BE(20), b[25]]; };
const [cw, ch] = size(manifest.icons.color);
if (cw !== 192 || ch !== 192) problems.push(`color icon must be 192x192 (is ${cw}x${ch})`);
const [ow, oh, otype] = size(manifest.icons.outline);
if (ow !== 32 || oh !== 32) problems.push(`outline icon must be 32x32 (is ${ow}x${oh})`);
if (otype !== 6) problems.push('outline icon must be RGBA (white on transparent)');
for (const t of [...(manifest.staticTabs ?? []), ...(manifest.configurableTabs ?? [])]) {
  for (const u of [t.contentUrl, t.configurationUrl, t.websiteUrl].filter(Boolean)) {
    const host = new URL(u).hostname;
    if (!manifest.validDomains.some((d) => d === host || (d.startsWith('*.') && host.endsWith(d.slice(1))))) problems.push(`${u} is not in validDomains`);
  }
}
if (problems.length) { console.error(`${dir}: manifest problems:\n- ${problems.join('\n- ')}`); process.exit(1); }
console.log(`${dir}: manifest ${manifest.manifestVersion} valid (${manifest.name.short} ${manifest.version})`);
