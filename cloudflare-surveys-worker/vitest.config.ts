import path from "node:path";
import { cloudflareTest, readD1Migrations } from "@cloudflare/vitest-plugin";
import { defineConfig } from "vite-plus";

export default defineConfig(async () => {
	const migrations = await readD1Migrations(path.join(import.meta.dirname, "migrations"));

	return {
		plugins: [
			cloudflareTest({
				config: true,
				miniflare: {
					bindings: {
						TEST_MIGRATIONS: migrations,
						RA_HMAC_SECRET: "test-only-hmac-secret-32-bytes-minimum-key",
						ADMIN_API_TOKEN: "test-only-admin-bearer-token-value",
					},
				},
			}),
		],
	};
});
