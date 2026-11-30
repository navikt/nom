import { UtvidKort } from "~/pages/OrganizationMastering/Common/CommonComponents";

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
    >
      <div>Test123</div>
    </UtvidKort>
  );
}
