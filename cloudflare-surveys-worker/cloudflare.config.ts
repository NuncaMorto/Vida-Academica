import { bindings, defineConfig } from "cf/config";
import * as entrypoint from "./src/index.ts" with { type: "cf-worker" };

export default defineConfig({
	worker: {
		name: "vida-academica-surveys",
		compatibilityDate: "2026-12-23",
		entrypoint,
		observability: {
			enabled: true,
			logs: { enabled: true },
			traces: { enabled: true, headSamplingRate: 0.05 },
			issues: { enabled: true },
		},
		env: {
			DB: bindings.d1({ name: "vida-academica-surveys" }),
			RA_HMAC_SECRET: bindings.secret(),
			ADMIN_API_TOKEN: bindings.secret(),
		},
	},
});
