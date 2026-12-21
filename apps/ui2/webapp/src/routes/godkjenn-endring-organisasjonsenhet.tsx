import { createFileRoute } from "@tanstack/react-router";

import { GodkjennOrgEnhetEndring } from "~/pages/OrganizationMastering/GodkjennOrgEnhetEndring";

export const Route = createFileRoute("/godkjenn-endring-organisasjonsenhet")({
  component: GodkjennOrgEnhetEndring,
  validateSearch: (
    search: Record<string, unknown>,
  ): {
    id?: string;
  } => {
    return {
      id: search.id ? (search.id as string) : undefined,
    };
  },
});
