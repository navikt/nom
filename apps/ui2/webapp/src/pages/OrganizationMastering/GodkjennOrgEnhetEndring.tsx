import { css } from "@emotion/react";
import { yupResolver } from "@hookform/resolvers/yup";
import { FileIcon, FloppydiskIcon } from "@navikt/aksel-icons";
import {
  BodyLong,
  Button,
  Heading,
  HGrid,
  HStack,
  Radio,
  RadioGroup,
  Textarea,
  VStack,
} from "@navikt/ds-react";
import { useQuery } from "@tanstack/react-query";
import React, { useState } from "react";
import {
  FormProvider,
  useController,
  useForm,
  useFormContext,
} from "react-hook-form";
import * as yup from "yup";

import { getOrgEnhet, getRessurs } from "~/api/react-query-endpoints";
import { useHasAdminAccess } from "~/api/useGetSession";
import { BekreftModal } from "~/components/BekreftModal";
import ContentWrapper from "~/components/ContentWrapper";
import { LabelWithValue } from "~/components/LabelWithValue";
import { LoaderWithText } from "~/components/LoaderWithText";
import ModalComponent from "~/components/modalProvider/ModalComponent";
import {
  ModalProvider,
  useModal,
} from "~/components/modalProvider/ModalProvider";
import { SmartLink } from "~/components/navigation/SmartLink";
import { ContainerWithHighlightedTop } from "~/pages/CreateResourcePage/components/ContainerWithHighlightedTop";
import { OrgEnhetsTypeNameMapping } from "~/pages/OrganisasjonsHierarkiPage/components/ValgtOrgEnhet";
import type { OrgEnhet, Ressurs } from "~/types/api-models";
import { NomNivaa, OrgEnhetsType } from "~/types/api-models";
import { formatDisplayDate, formatVisningsnavn } from "~/utils";

import {
  IkkeTilgangRedigering,
  OrgEnhetIkkeFunnet,
  OrgEnhetInfo,
  RessursIkkeFunnet,
  ShadowDialogueBox,
} from "./Common/CommonComponents";

export type OrgEndringUtkast = {
  utkastNavn: string;
  registrertDato: string;
  registrertAvRessursId: string;
  utkastId: string;
  orgEndringInfoList: OrgEndringInfo[];
};

export type OrgEndringInfo = {
  endringId: string;
  endringstype: string;
  id?: string;
  navn?: string;
  startdato?: string;
  leder?: string;
  kostnadssted?: string;
  orgEnhetType?: OrgEnhetsType;
  tilgangsenhet?: string;
  nomNivaa?: NomNivaa;
  overordnetEnhet?: string;
};

export const testendring2: OrgEndringUtkast = {
  utkastNavn: "Hans Petters Utkast2",
  registrertDato: "2026-12-01",
  registrertAvRessursId: "X969122",
  utkastId: "1234",
  orgEndringInfoList: [
    {
      endringId: "5432",
      endringstype: "opprett",
      navn: "Hans Petters Nye Enhet",
      startdato: "2027-01-01",
      leder: "X969122",
      kostnadssted: "123456",
      orgEnhetType: OrgEnhetsType.DIREKTORAT,
      tilgangsenhet: "2990",
      nomNivaa: NomNivaa.ARBEIDSOMRAADE,
      overordnetEnhet: "ha653z",
    },
  ],
};

export const GodkjennOrgEnhetEndring = () => {
  const testendring: OrgEnhetEndring = {
    registrertDato: "2026-12-01",
    registrertAvRessursId: "X969122",
    saksnummer: "1234",
    orgEnhetInfo: {
      navn: "Hans Petters Nye Enhet",
      startdato: "2027-01-01",
      leder: "X969122",
      kostnadssted: "123456",
      orgEnhetType: OrgEnhetsType.DIREKTORAT,
      tilgangsenhet: "2990",
      nomNivaa: NomNivaa.ARBEIDSOMRAADE,
      overordnetEnhet: "ha653z",
    },
  };

  const hasAdminAccess = useHasAdminAccess();

  if (!hasAdminAccess) {
    return (
      <ContentWrapper>
        <IkkeTilgangRedigering />
      </ContentWrapper>
    );
  }

  return (
    <ContentWrapper>
      <ModalProvider>
        <ContainerWithHighlightedTop padding={24}>
          <FormView endring={testendring} />
        </ContainerWithHighlightedTop>

        <ModalComponent />
      </ModalProvider>
    </ContentWrapper>
  );
};

function FormView({ endring }: { endring: OrgEnhetEndring }) {
  const overliggendeOrgEnhetQuery = useQuery({
    queryKey: getOrgEnhet.queryKey(endring.orgEnhetInfo.overordnetEnhet),
    queryFn: () => getOrgEnhet.queryFn(endring.orgEnhetInfo.overordnetEnhet),
  });

  const lederRessursQuery = useQuery({
    queryKey: getRessurs.queryKey(endring.orgEnhetInfo.leder),
    queryFn: () => getRessurs.queryFn(endring.orgEnhetInfo.leder),
  });

  const lederRessurs = lederRessursQuery.data;

  const overliggendeOrgEnhet = overliggendeOrgEnhetQuery.data;

  if (overliggendeOrgEnhetQuery.isLoading || lederRessursQuery.isLoading) {
    return <LoaderWithText>Laster...</LoaderWithText>;
  }

  if (!overliggendeOrgEnhet) {
    return <OrgEnhetIkkeFunnet />;
  }

  if (!lederRessurs) {
    return <RessursIkkeFunnet />;
  }

  return (
    <VStack gap="space-32">
      <Heading level="2" size="medium">
        Utkast til organisasjonsenhet
      </Heading>

      <MetadataDisplay endring={endring} />

      <GodkjennEndringForm
        endring={endring}
        lederRessurs={lederRessurs}
        overliggendeOrgEnhet={overliggendeOrgEnhet}
      />
    </VStack>
  );
}

function GodkjennEndringForm({
  endring,
  lederRessurs,
  overliggendeOrgEnhet,
}: {
  endring: OrgEnhetEndring;
  lederRessurs: Ressurs;
  overliggendeOrgEnhet: OrgEnhet;
}) {
  const [godkjent, setGodkjent] = useState<boolean | undefined>(undefined);

  const methods = useForm({
    resolver: yupResolver(validationSchema),
    defaultValues: { kommentar: "" },
  });

  const { showModal } = useModal();

  const onValid = async (values: yup.InferType<typeof validationSchema>) => {
    const request: GodkjennOrgEndringRequest = {
      saksnummer: endring.saksnummer,
      godkjent: !!godkjent,
      kommentar: values.kommentar ?? "",
    };

    await showModal(
      <BekreftModal
        content={
          <GodkjennOrgEndringModalContent
            kommentar={request.kommentar}
            godkjent={request.godkjent}
          />
        }
        heading={godkjent ? "Bekreft godkjenning" : "Bekreft avvisning"}
      />,
    )
      .then(() => {})
      .catch(() => {});
  };

  return (
    <FormProvider {...methods}>
      <form onSubmit={methods.handleSubmit(onValid)}>
        <VStack gap="space-32">
          <NyEnhetInfo
            orgEnhetInfo={endring.orgEnhetInfo}
            lederRessurs={lederRessurs}
          />

          <OrgEnhetInfo
            heading="Enheten blir opprettet under"
            orgEnhet={overliggendeOrgEnhet}
            displayKostnadssted
          />

          <GodkjennEndring onChange={setGodkjent} />

          <SubmitSection godkjent={godkjent} />
        </VStack>
      </form>
    </FormProvider>
  );
}

function SubmitSection({ godkjent }: { godkjent: boolean | undefined }) {
  if (godkjent === undefined) {
    return;
  }

  return (
    <>
      {!godkjent && <KommentarSection />}

      <ButtonSection godkjent={godkjent} />
    </>
  );
}

function KommentarSection() {
  const { register } = useFormContext();

  const { fieldState } = useController({
    name: "kommentar",
  });

  return (
    <ShadowDialogueBox>
      <VStack gap="space-16">
        <HStack
          css={css`
            align-items: center;
          `}
          gap="space-4"
        >
          <FileIcon title="a11y-title" fontSize="1.5rem" />

          <Heading level="3" size="medium">
            Kommentar
          </Heading>
        </HStack>

        <Textarea
          label="Tilbakemelding"
          {...register("kommentar")}
          error={fieldState.error?.message}
        />
      </VStack>
    </ShadowDialogueBox>
  );
}

function ButtonSection({ godkjent }: { godkjent: boolean }) {
  return (
    <div
      css={css`
        display: flex;
        justify-content: end;
        gap: var(--ax-space-16);
      `}
    >
      <SmartLink href="/organisasjonsmastring">
        <Button variant="secondary">Tilbake</Button>
      </SmartLink>

      <Button icon={<FloppydiskIcon aria-hidden />} type="submit">
        {godkjent ? "Lagre" : "Send tilbake"}
      </Button>
    </div>
  );
}

function MetadataDisplay({ endring }: { endring: OrgEnhetEndring }) {
  return (
    <HStack
      css={css`
        font-size: var(--ax-font-size-large);
        row-gap: var(--ax-space-4);
      `}
      gap="space-16"
    >
      <LabelWithValue
        label="Registrert dato"
        value={formatDisplayDate(endring.registrertDato)}
      />

      <LabelWithValue
        label="Registrert av"
        value={endring.registrertAvRessursId}
      />

      <LabelWithValue label="Saksnummer" value={endring.saksnummer} />
    </HStack>
  );
}

function NyEnhetInfo({
  orgEnhetInfo,
  lederRessurs,
}: {
  orgEnhetInfo: OrgEnhetInfo;
  lederRessurs: Ressurs;
}) {
  return (
    <HGrid
      columns="max-content max-content"
      gap="space-16"
      css={css`
        background-color: #ebf4a9;
        padding: var(--ax-space-16) var(--ax-space-24);
        border-radius: var(--ax-radius-12);
      `}
    >
      <LabelWithValue label="Navn" value={orgEnhetInfo.navn} split />

      <LabelWithValue
        label="Startdato"
        value={formatDisplayDate(orgEnhetInfo.startdato)}
        split
      />

      <LabelWithValue
        label="Leder"
        value={`${formatVisningsnavn(lederRessurs.visningsnavn)} (${orgEnhetInfo.leder})`}
        split
      />

      <LabelWithValue
        label="Kostnadssted"
        value={orgEnhetInfo.kostnadssted}
        split
      />

      <LabelWithValue
        label="Enhetstype"
        value={OrgEnhetsTypeNameMapping[orgEnhetInfo.orgEnhetType]}
        split
      />
    </HGrid>
  );
}

function GodkjennEndring({ onChange }: { onChange: (value: boolean) => void }) {
  return (
    <ShadowDialogueBox>
      <VStack gap="space-16">
        <HStack
          css={css`
            align-items: center;
          `}
          gap="space-4"
        >
          <FileIcon title="a11y-title" fontSize="1.5rem" />

          <Heading level="3" size="medium">
            Godkjenner du opprettelsen?
          </Heading>
        </HStack>

        <RadioGroup
          legend="Jeg har sett på alle detaljene og vurdert om det som er registrert er riktig."
          onChange={onChange}
        >
          <HStack gap="space-24">
            <Radio value={true}>Godkjent</Radio>
            <Radio value={false}>Ikke godkjent</Radio>
          </HStack>
        </RadioGroup>
      </VStack>
    </ShadowDialogueBox>
  );
}

function GodkjennOrgEndringModalContent({
  kommentar,
  godkjent,
}: {
  kommentar: string;
  godkjent: boolean;
}) {
  if (!godkjent) {
    if (kommentar === "") {
      return <BodyLong>Avvis og send tilbake endring uten kommentar.</BodyLong>;
    }

    return (
      <VStack gap="space-8">
        <BodyLong>
          Avvis og send tilbake endring med følgende kommentar:
        </BodyLong>

        <BodyLong>
          <b>{kommentar}</b>
        </BodyLong>
      </VStack>
    );
  }

  return <BodyLong>Bekreft godkjenning av endring.</BodyLong>;
}

const validationSchema = yup.object({
  kommentar: yup.string(),
});

export type OrgEnhetEndring = {
  registrertDato: string;
  registrertAvRessursId: string;
  saksnummer: string;
  orgEnhetInfo: OrgEnhetInfo;
};

export type OrgEnhetInfo = {
  navn: string;
  startdato: string;
  leder: string;
  kostnadssted: string;
  orgEnhetType: OrgEnhetsType;
  tilgangsenhet: string;
  nomNivaa: NomNivaa;
  overordnetEnhet: string;
};

type GodkjennOrgEndringRequest = {
  saksnummer: string;
  godkjent: boolean;
  kommentar: string;
};
