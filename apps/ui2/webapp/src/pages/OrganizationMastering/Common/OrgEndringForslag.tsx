import { UtvidKort } from "~/pages/OrganizationMastering/Common/CommonComponents";
import { Tag, VStack } from "@navikt/ds-react";
import {
  OrgEndringInfo,
  OrgEndringUtkast,
} from "~/pages/OrganizationMastering/GodkjennOrgEnhetEndring";
import { useQuery } from "@tanstack/react-query";
import { getRessurs } from "~/api/react-query-endpoints";
import { formatVisningsnavn } from "~/utils";
import { css } from "@emotion/react";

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
      <div
        css={css`
          margin-left: var(--ax-space-16);
        `}
      >
        <VStack gap="space-32">
          {utkast.orgEndringInfoList.map((endring) => {
            return (
              <OrgEndringKortVisning
                endring={endring}
                key={endring.endringId}
              />
            );
          })}
        </VStack>
      </div>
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
