// Makes a throwaway RSA key for the Teams bot tests: writes the private key (PKCS#8 PEM) to argv[2]
// and prints the public JWKS, which run.sh hands to the Worker as TEAMS_BOT_TEST_JWKS.
import crypto from 'node:crypto';
import fs from 'node:fs';
const { publicKey, privateKey } = crypto.generateKeyPairSync('rsa', { modulusLength: 2048 });
fs.writeFileSync(process.argv[2], privateKey.export({ type: 'pkcs8', format: 'pem' }));
const jwk = publicKey.export({ format: 'jwk' });
console.log(JSON.stringify({ keys: [{ kid: 'test-key', kty: 'RSA', n: jwk.n, e: jwk.e, endorsements: ['msteams'] }] }));
