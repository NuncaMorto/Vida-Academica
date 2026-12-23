const encoder = new TextEncoder();

function bufferToHex(buffer: ArrayBuffer): string {
	const bytes = new Uint8Array(buffer);
	let out = "";
	for (const byte of bytes) {
		out += byte.toString(16).padStart(2, "0");
	}
	return out;
}

/**
 * Derives a survey-scoped, irreversible voter identifier using HMAC-SHA256.
 *
 * Input `raClientHash` is already SHA-256("vida-academica:ra:v1:" + normalizedRA) computed on-device.
 * Scoping by `surveyId` ensures responses are unlinkable across different surveys, while the server
 * secret prevents offline brute-force against UFOP's small RA keyspace (~2M combinations).
 */
export async function deriveVoterHash(
	secret: string,
	surveyId: string,
	raClientHash: string,
): Promise<string> {
	const key = await crypto.subtle.importKey(
		"raw",
		encoder.encode(secret),
		{ name: "HMAC", hash: "SHA-256" },
		false,
		["sign"],
	);
	const message = `survey:${surveyId}:${raClientHash.toLowerCase()}`;
	const signature = await crypto.subtle.sign("HMAC", key, encoder.encode(message));
	return bufferToHex(signature);
}

/**
 * Constant-time verification for Bearer admin token.
 * Hashes both values to a fixed 32-byte SHA-256 digest before comparing so length is never leaked.
 */
export async function verifyBearerToken(
	authHeader: string | null,
	expectedToken: string,
): Promise<boolean> {
	if (!authHeader || !expectedToken) {
		return false;
	}
	const prefix = "Bearer ";
	if (!authHeader.startsWith(prefix)) {
		return false;
	}
	const providedToken = authHeader.slice(prefix.length).trim();
	if (!providedToken) {
		return false;
	}
	const [providedDigest, expectedDigest] = await Promise.all([
		crypto.subtle.digest("SHA-256", encoder.encode(providedToken)),
		crypto.subtle.digest("SHA-256", encoder.encode(expectedToken)),
	]);
	return crypto.subtle.timingSafeEqual(providedDigest, expectedDigest);
}
