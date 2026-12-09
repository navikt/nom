import { UtvidKort } from "~/pages/OrganizationMastering/Common/CommonComponents";
import { Tag } from "@navikt/ds-react";

export function OrgEndringForslag() {
  return (
    <UtvidKort
      defaultOpen
      heading="(Utkast) - Ny avdeling for kakespising"
      subHeading={
        <>
          Sendt inn av: <b>Testperson</b>
        </>
      }
      tags={<Tag variant="neutral">Utkast</Tag>}
    >
      <div>Test123</div>
    </UtvidKort>
  );
}
