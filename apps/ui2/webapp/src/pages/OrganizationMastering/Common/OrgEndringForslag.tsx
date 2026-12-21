import { Tag } from "@navikt/ds-react";
import { useQuery } from "@tanstack/react-query";

import { getRessurs } from "~/api/react-query-endpoints";
import { UtvidKort } from "~/pages/OrganizationMastering/Common/CommonComponents";
import type {
  OrgEndringInfo,
  OrgEndringUtkast,
} from "~/pages/OrganizationMastering/GodkjennOrgEnhetEndring";
import { formatVisningsnavn } from "~/utils";

export function OrgEndringForslag({ utkast }: { utkast: OrgEndringUtkast }) {
  const sendtInnAvRessursQuery = useQuery({
    queryKey: getRessurs.queryKey(utkast.registrertAvRessursId),
    queryFn: () => getRessurs.queryFn(utkast.registrertAvRessursId),
  });

  const sendtInnAvRessurs = sendtInnAvRessursQuery.data;

  return (
    <UtvidKort
      defaultOpen
      heading={utkast.utkastNavn}
      subHeading={
        <>
          Sendt inn av:{" "}
          <b>{formatVisningsnavn(sendtInnAvRessurs?.visningsnavn)}</b>
        </>
      }
      tags={<Tag variant="neutral">Utkast</Tag>}
      newBackground
    >
      Placeholder
    </UtvidKort>
  );
}

function OrgEndringKortVisning({ endring }: { endring: OrgEndringInfo }) {
  if (endring.endringstype === "opprett") {
    return <OpprettOrgEnhetEndring endring={endring} />;
  }
}

function OpprettOrgEnhetEndring({ endring }: { endring: OrgEndringInfo }) {
  return <div>{JSON.stringify(endring)}</div>;
}
