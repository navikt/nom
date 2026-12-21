import { css } from "@emotion/react";
import { ChevronDownIcon, ChevronUpIcon } from "@navikt/aksel-icons";
import {
  Alert,
  BodyShort,
  Button,
  Heading,
  Select,
  VStack,
} from "@navikt/ds-react";
import { useQuery } from "@tanstack/react-query";
import type { ReactNode } from "react";
import React, { useState } from "react";
import {
  type FieldError,
  useController,
  useFormContext,
} from "react-hook-form";

import { getAlleKostnadssteder } from "~/api/react-query-endpoints";
import { Divider } from "~/components/Divider";
import { EnhetKontekstInfo } from "~/components/EnhetKontekstInfo";
import {
  BasicSelect,
  SelectLayoutWrapper,
} from "~/components/select/CustomSelectComponents";
import {
  NomNivaaNameMapping,
  OrgEnhetsTypeNameMapping,
} from "~/pages/OrganisasjonsHierarkiPage/components/ValgtOrgEnhet";
import {
  type KostnadsstedResponse,
  NomNivaa,
  type OrgEnhet,
  OrgEnhetsType,
} from "~/types/api-models";

export function OrgEnhetIkkeFunnet() {
  return <Alert variant="error">Organisasjonsenheten ble ikke funnet</Alert>;
}

export function RessursIkkeFunnet() {
  return <Alert variant="error">Ressursen ble ikke funnet</Alert>;
}

export function IkkeTilgangRedigering() {
  return (
    <Alert variant="error">
      Du har ikke tilgang til å redigere denne organisasjonsenheten
    </Alert>
  );
}

export function OrgEnhetInfo({
  orgEnhet,
  heading,
  internalHeading,
  displayKostnadssted,
}: {
  orgEnhet: OrgEnhet;
  heading?: string;
  internalHeading?: string;
  displayKostnadssted?: boolean;
}) {
  return (
    <VStack gap="space-8">
      {!!heading && (
        <Heading level="2" size="small">
          {heading}
        </Heading>
      )}

      <div
        css={css`
          background-color: #deecef;
          padding: var(--ax-space-16) var(--ax-space-24);
          border-radius: var(--ax-radius-12);
          display: grid;
        `}
      >
        <VStack gap="space-8">
          {!!internalHeading && (
            <Heading level="1" size="xsmall">
              {internalHeading}
            </Heading>
          )}

          <BodyShort
            css={css`
              font-size: var(--ax-font-size-xlarge);
            `}
          >
            <b>{orgEnhet.navn}</b>
          </BodyShort>

          <EnhetKontekstInfo
            orgEnhet={orgEnhet}
            displayKostnadssted={displayKostnadssted}
          />
        </VStack>
      </div>
    </VStack>
  );
}

export function KostnadsstedSelectFormPart({
  name,
  kostnadssteder,
  label = "Kostnadssted",
  description,
  helpText,
  isClearable = false,
}: {
  name: string;
  kostnadssteder?: KostnadsstedResponse[];
  label?: string;
  description?: string;
  helpText?: string;
  isClearable?: boolean;
}) {
  const { field, fieldState } = useController({ name });

  return (
    <KostnadsstedSelect
      description={description}
      error={fieldState.error}
      helpText={helpText}
      isClearable={isClearable}
      kostnadssteder={kostnadssteder}
      label={label}
      onChange={field.onChange}
      value={field.value}
    />
  );
}

export function KostnadsstedSelect({
  kostnadssteder,
  label,
  description,
  onChange,
  error,
  value,
  helpText,
  isClearable = false,
}: {
  kostnadssteder?: KostnadsstedResponse[];
  label: string;
  description?: string;
  onChange: (s: string | null) => void;
  error?: FieldError;
  value?: string;
  helpText?: string;
  isClearable?: boolean;
}) {
  const alleKostnadsstederQuery = useQuery({
    queryKey: getAlleKostnadssteder.queryKey(),
    queryFn: () => getAlleKostnadssteder.queryFn(),
    enabled: !kostnadssteder,
  });

  const alleKostnadssteder = alleKostnadsstederQuery.data ?? [];

  const optionKostnadssteder = kostnadssteder ?? alleKostnadssteder;

  const options = optionKostnadssteder
    .map((kostnadssted) => kostnadsstedOption(kostnadssted))
    .sort((a, b) => (a.value ?? "").localeCompare(b.value ?? "", "no"));

  const currentOption = options.find((option) => option.value === value);

  return (
    <SelectLayoutWrapper
      description={description}
      error={error}
      helpText={helpText}
      htmlFor="Kostnadssted"
      label={label}
    >
      <BasicSelect
        inputId="Kostnadssted"
        isClearable={isClearable}
        onChange={(option) => onChange(option?.value ?? null)}
        options={options}
        placeholder="Søk etter kostnadssted"
        value={currentOption}
      />
    </SelectLayoutWrapper>
  );
}

function kostnadsstedOption(kostnadssted: KostnadsstedResponse) {
  return {
    label: `${kostnadssted.kostnadsstedId}: ${kostnadssted.navn}`,
    value: kostnadssted.kostnadsstedId,
  };
}

export function OrgEnhetTypeSelect({
  name,
  emptyOption = true,
  fullWidth = false,
}: {
  name: string;
  emptyOption?: boolean;
  fullWidth?: boolean;
}) {
  const methods = useFormContext();

  const { fieldState } = useController({ name });

  return (
    <Select
      css={css`
        width: ${fullWidth ? "100%" : "fit-content"};
      `}
      {...methods.register(name)}
      error={fieldState.error?.message}
      label="Organisasjonsenhetstype"
    >
      {emptyOption && <option value="" />}

      {Object.values(OrgEnhetsType)
        .filter((orgEnhetsType) => orgEnhetsType !== OrgEnhetsType.DIR)
        .map((orgEnhetsType) => (
          <option key={orgEnhetsType} value={orgEnhetsType}>
            {OrgEnhetsTypeNameMapping[orgEnhetsType]}
          </option>
        ))}
    </Select>
  );
}

export function NomNivaaSelect({
  name,
  emptyOption = true,
  fullWidth = false,
}: {
  name: string;
  emptyOption?: boolean;
  fullWidth?: boolean;
}) {
  const methods = useFormContext();

  const { fieldState } = useController({ name });

  return (
    <Select
      css={css`
        width: ${fullWidth ? "100%" : "fit-content"};
      `}
      {...methods.register(name)}
      error={fieldState.error?.message}
      label="NOM-nivå"
    >
      {emptyOption && <option />}

      {Object.values(NomNivaa).map((nomNivaa) => (
        <option key={nomNivaa} value={nomNivaa}>
          {NomNivaaNameMapping[nomNivaa]}
        </option>
      ))}
    </Select>
  );
}

export function ShadowDialogueBox({ children }: { children: ReactNode }) {
  return (
    <div
      css={css`
        padding: var(--ax-space-16) var(--ax-space-20);
        border-radius: var(--ax-radius-12);
        border: 1px solid var(--ax-border-neutral-subtleA);
        box-shadow:
          0 1px 1px 0 #0000000f,
          0 1px 3px -1px #00000026,
          0 4px 6px 0 #00000026;
      `}
    >
      {children}
    </div>
  );
}

export function UtvidKort({
  defaultOpen = false,
  heading,
  subHeading,
  children,
  tags,
  newBackground = false,
}: {
  defaultOpen?: boolean;
  heading: string | ReactNode;
  subHeading?: string | ReactNode;
  children: ReactNode;
  tags?: ReactNode;
  newBackground?: boolean;
}) {
  const [expanded, setExpanded] = useState(defaultOpen);

  return (
    <div
      css={css`
        background: ${newBackground ? "#EBF4A9" : "#eef6fc"};
        border: 2px solid ${newBackground ? "#CFDA6C" : "#457c9d"};
        border-radius: var(--ax-radius-8);
        display: block;
      `}
    >
      <div
        css={css`
          display: block;
          padding: var(--ax-space-16) var(--ax-space-24);
          border-radius: inherit;
          cursor: pointer;

          :hover {
            background: var(--nom-secondary-hover);
          }
        `}
        onClick={() => {
          setExpanded(!expanded);
        }}
      >
        <div
          css={css`
            width: 100%;
            display: flex;
            justify-content: space-between;
          `}
        >
          <VStack
            css={css`
              align-self: center;
            `}
            gap="space-4"
          >
            <Heading level="3" size="medium">
              {heading}
            </Heading>

            {subHeading && <BodyShort>{subHeading}</BodyShort>}
          </VStack>

          <div
            css={css`
              display: flex;
              align-items: center;
              height: fit-content;
              align-self: center;
            `}
          >
            <VStack gap="space-2">{tags}</VStack>

            <Button
              icon={expanded ? <ChevronUpIcon /> : <ChevronDownIcon />}
              iconPosition="right"
              css={css`
                height: fit-content;
                align-self: center;
              `}
              onClick={() => setExpanded(!expanded)}
              type="button"
              variant="tertiary"
            />
          </div>
        </div>
      </div>

      <div
        css={css`
          padding: 0 var(--ax-space-24) var(--ax-space-16);
          display: ${expanded ? "block" : "none"};
        `}
      >
        <Divider noMargins />

        <div
          css={css`
            margin-top: var(--ax-space-16);
          `}
        >
          {children}
        </div>
      </div>
    </div>
  );
}
