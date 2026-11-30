import { UtvidKort } from "~/pages/OrganizationMastering/Common/CommonComponents";

export function OrgEndringForslag() {
  return (
    <UtvidKort
      heading={"Test"}
      defaultOpen
      subHeading={
        <>
          Leder: <b>Testperson</b>
        </>
      }
    >
      <div>Test123</div>
    </UtvidKort>
  );
}
