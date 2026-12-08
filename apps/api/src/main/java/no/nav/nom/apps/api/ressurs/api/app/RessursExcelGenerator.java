package no.nav.nom.apps.api.ressurs.api.app;

import lombok.extern.slf4j.Slf4j;
import no.nav.nom.apps.api.authorize.AuthResolver;
import no.nav.nom.apps.api.orgenhet.OrgenhetService;
import no.nav.nom.apps.api.orgtilknytning.dvh.PeriodeUtil;
import no.nav.nom.apps.api.ressurs.api.dto.Ressurs;
import no.nav.nom.contract.nom.state.OrgEnhetState;
import no.nav.nom.contract.nom.state.OrgtilknytningState;
import no.nav.nom.libs.state.orgenhet.OrgEnhetStateRepository;
import no.nav.nom.libs.state.orgtilknytning.OrgtilknytningStateRepository;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.util.AreaReference;
import org.apache.poi.ss.util.CellReference;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFTable;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.jspecify.annotations.NonNull;
import org.springframework.stereotype.Component;

import jakarta.annotation.Nullable;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static java.util.Objects.isNull;
import static java.util.Objects.nonNull;
import static java.util.Objects.requireNonNullElse;

@Slf4j
@Component
public class RessursExcelGenerator {

    public static final String UKJENT = "UKJENT";
    private final OrgtilknytningStateRepository orgtilknytningStateRepository;
    private final OrgEnhetStateRepository orgEnhetStateRepository;
    private final OrgenhetService orgenhetService;

    private static final Map<String, String> sektorMap = Map.of(
        "NAV_STATLIG", "Statlig",
        "NAV_KOMMUNAL", "Kommunal",
        "EKSTERN", "Ekstern"
    );
    private final AuthResolver authResolver;
    private final RessursRestService ressursRestService;

    public RessursExcelGenerator(
        OrgtilknytningStateRepository orgtilknytningStateRepository,
        OrgEnhetStateRepository orgEnhetStateRepository,
        OrgenhetService orgenhetService,
        AuthResolver authResolver,
        RessursRestService ressursRestService
    ) {
        this.orgtilknytningStateRepository = orgtilknytningStateRepository;
        this.orgEnhetStateRepository = orgEnhetStateRepository;
        this.orgenhetService = orgenhetService;
        this.authResolver = authResolver;
        this.ressursRestService = ressursRestService;
    }

    public void generate(HttpServletResponse response, List<String> navidenter, String topOrgEnhetId) {
        var kanSeSluttdato = authResolver.kanOppretteRessurs(topOrgEnhetId);
        var underliggendeEnheter = orgenhetService.findAllUnderliggendeOrgenheter(topOrgEnhetId);
        var otMap = orgtilknytningStateRepository.findByNavidentIn(navidenter).stream()
            .filter(orgEnhetIdMatches(topOrgEnhetId, underliggendeEnheter))
            .filter(PeriodeUtil::isCurrentOrFuturePeriod)
            .collect(Collectors.groupingBy(
                OrgtilknytningState::navident
            ));

        var orgenhetNavnMap = orgEnhetStateRepository.findByIdIn(
            otMap.values().stream()
                .flatMap(List::stream)
                .map(OrgtilknytningState::orgEnhetId)
                .collect(Collectors.toSet())
        ).stream().collect(Collectors.toMap(OrgEnhetState::id, orgEnhet -> orgEnhet));

        List<ExcelRows> excelRows = new ArrayList<>();

        var ressurser = ressursRestService.findRessurserByNavident(navidenter);
        for (Ressurs ressurs : ressurser) {
            var entry = otMap.get(ressurs.state().navident());
            if (entry == null || entry.isEmpty()) {
                log.error("Ressurs {} har ingen OTer.", ressurs.state().navident());
                excelRows.add(createExcelRow(
                        ressurs,
                        null,
                        null,
                        null,
                        null,
                        kanSeSluttdato
                    )
                );
            } else {
                String dolTilgangsenhet = "";
                var isDol = entry.stream().filter(OrgtilknytningState::erDagligOppfolging).filter(PeriodeUtil::isCurrentPeriod).findFirst();
                if (isDol.isPresent()) {
                    dolTilgangsenhet = orgEnhetStateRepository.findById(isDol.get().orgEnhetId()).map(OrgEnhetState::tilgangsenhetId).orElse("");
                } else {
                    var optionalOt = orgtilknytningStateRepository.findByNavident(ressurs.state().navident())
                        .stream()
                        .filter(OrgtilknytningState::erDagligOppfolging)
                        .filter(PeriodeUtil::isCurrentPeriod)
                        .findFirst();

                    if (optionalOt.isPresent()) {
                        dolTilgangsenhet = orgEnhetStateRepository.findById(optionalOt.get().orgEnhetId()).map(OrgEnhetState::tilgangsenhetId).orElse("");
                    }

                }
                var gyldigFomCandidates = entry.stream().map(OrgtilknytningState::gyldigFom).filter(Objects::nonNull).toList();
                var gyldigFom = Collections.min(gyldigFomCandidates);

                var orgEnhetIder = entry.stream()
                    .map(OrgtilknytningState::orgEnhetId)
                    .distinct()
                    .toList();

                for (String orgEnhetId : orgEnhetIder) {
                    var orgEnhetState = orgenhetNavnMap.get(orgEnhetId);
                    excelRows.add(createExcelRow(ressurs, orgEnhetId, orgEnhetState, dolTilgangsenhet, gyldigFom, kanSeSluttdato));
                }
            }
        }

        excelRows.sort(
            Comparator.comparing(ExcelRows::orgNavn, Comparator.nullsLast(String::compareTo))
                .thenComparing(ExcelRows::etternavn, Comparator.nullsLast(String::compareTo))
        );

        generateWorkBook(response, kanSeSluttdato, excelRows);
    }

    private static void generateWorkBook(HttpServletResponse response, boolean kanSeSluttdato, List<ExcelRows> excelRows) {
        try (Workbook workbook = new XSSFWorkbook()) {
            var sheet = workbook.createSheet("Ressurser");
            var rowcount = 0;

            addRow(sheet.createRow(rowcount++), null, kanSeSluttdato);

            for (ExcelRows excelRow : excelRows) {
                addRow(
                    sheet.createRow(rowcount++),
                    excelRow,
                    kanSeSluttdato
                );
            }

            sheet.createFreezePane(0, 1);

            XSSFSheet xssfSheet = (XSSFSheet) sheet;
            int lastRow = xssfSheet.getLastRowNum();
            int lastColumn = xssfSheet.getRow(0).getLastCellNum() - 1;

            AreaReference areaRef = new AreaReference(
                new CellReference(0, 0),
                new CellReference(lastRow, lastColumn),
                xssfSheet.getWorkbook().getSpreadsheetVersion()
            );

            XSSFTable table = xssfSheet.createTable(areaRef);
            table.setName("RessursTable");
            table.setDisplayName("RessursTable");

            table.getCTTable().addNewTableStyleInfo().setName("TableStyleMedium4");
            table.setStyleName("TableStyleMedium4");
            table.getCTTable().setTotalsRowShown(false);
            table.getCTTable().getTableStyleInfo().setShowRowStripes(true);
            table.getCTTable().getTableStyleInfo().setShowColumnStripes(false);
            table.getCTTable().addNewAutoFilter();

            for (int col = 0; col <= lastColumn; col++) {
                sheet.autoSizeColumn(col);
            }

            workbook.write(response.getOutputStream());
        } catch (IOException ioException) {
            throw new RuntimeException("IO-Exception", ioException);
        } catch (Exception e) {
            log.error("Feil ved generering av ressurs-Excel", e);
            throw e;
        }
    }

    private static @NonNull Predicate<OrgtilknytningState> orgEnhetIdMatches(String topOrgEnhetId, List<String> underliggendeEnheter) {
        return ot -> ot.orgEnhetId().equals(topOrgEnhetId) || underliggendeEnheter.contains(ot.orgEnhetId());
    }

    private static void addRow(Row row, ExcelRows excelRows, boolean kanSeSluttdato) {
        var kolonne = 0;
        var navident = row.createCell(kolonne++, CellType.STRING);
        var etternavn = row.createCell(kolonne++, CellType.STRING);
        var fornavn = row.createCell(kolonne++, CellType.STRING);
        var mellomnavn = row.createCell(kolonne++, CellType.STRING);
        var sektor = row.createCell(kolonne++, CellType.STRING);
        var orgId = row.createCell(kolonne++, CellType.STRING);
        var agressoId = row.createCell(kolonne++, CellType.STRING);
        var orgNavn = row.createCell(kolonne++, CellType.STRING);
        var fom = row.createCell(kolonne++, CellType.STRING);
        var jobbtelefon = row.createCell(kolonne++, CellType.STRING);
        var privatTelefon = row.createCell(kolonne++, CellType.STRING);
        var epost = row.createCell(kolonne++, CellType.STRING);
        if (kanSeSluttdato) {
            row.createCell(kolonne++, CellType.STRING).setCellValue(excelRows == null ? "Sluttdato" : excelRows.sluttdato());
        }
        var dolTilgangsenhet = row.createCell(kolonne++, CellType.STRING);
        var tilgangsenhet = row.createCell(kolonne, CellType.STRING);


        if (excelRows == null) {
            navident.setCellValue("Navident");
            etternavn.setCellValue("Etternavn");
            fornavn.setCellValue("Fornavn");
            mellomnavn.setCellValue("Mellomnavn");
            sektor.setCellValue("Sektor");
            orgId.setCellValue("Organisasjonsenhet ID");
            agressoId.setCellValue("Agresso ID");
            orgNavn.setCellValue("Organisasjonsenhet Navn");
            fom.setCellValue("Fra og med");
            jobbtelefon.setCellValue("Jobbtelefon");
            privatTelefon.setCellValue("Privat telefon");
            epost.setCellValue("Epost");
            tilgangsenhet.setCellValue("Tilgangsenhet");
            dolTilgangsenhet.setCellValue("Tilgangsenhet - DOL");
        } else {
            navident.setCellValue(excelRows.navident());
            etternavn.setCellValue(excelRows.etternavn());
            fornavn.setCellValue(excelRows.fornavn());
            mellomnavn.setCellValue(excelRows.mellomnavn());
            sektor.setCellValue(excelRows.sektor());
            orgId.setCellValue(excelRows.orgId());
            agressoId.setCellValue(excelRows.agressoId());
            orgNavn.setCellValue(excelRows.orgNavn());
            fom.setCellValue(excelRows.fom());
            jobbtelefon.setCellValue(excelRows.jobbtelefon());
            privatTelefon.setCellValue(excelRows.privatTelefon());
            epost.setCellValue(excelRows.epost());
            tilgangsenhet.setCellValue(excelRows.tilgangsenhet());
            dolTilgangsenhet.setCellValue(excelRows.dolTilgangsenhet());
        }
    }

    private ExcelRows createExcelRow(
        Ressurs ressurs,
        @Nullable String orgEnhetId,
        @Nullable OrgEnhetState orgEnhetState,
        String dolTilgangsenhet,
        LocalDate gyldigFom,
        boolean kanSeSluttdato
    ) {
        var enhet = Optional.ofNullable(orgEnhetState);
        return new ExcelRows(
            ressurs.state().navident(),
            ressurs.state().visningsnavn().etternavn(),
            ressurs.state().visningsnavn().fornavn(),
            ressurs.state().visningsnavn().mellomnavn().orElse(null),
            sektorMap.get(ressurs.state().sektor().name()),
            requireNonNullElse(orgEnhetId, UKJENT),
            enhet.map(OrgEnhetState::agressoId).orElse(UKJENT),
            enhet.map(OrgEnhetState::navn).orElse(UKJENT),
            isNull(gyldigFom) ? UKJENT : gyldigFom.format(DateTimeFormatter.ofPattern("dd.MM.yyyy")),
            nonNull(ressurs.state().jobbtelefon()) ? ressurs.state().jobbtelefon().nummer() : "",
            requireNonNullElse(ressurs.state().primaryTelefonnummer(), ""),
            ressurs.epost(),
            kanSeSluttdato && nonNull(ressurs.state().sluttdato()) ? ressurs.state().sluttdato().toString() : null,
            enhet.map(OrgEnhetState::tilgangsenhetId).orElse(UKJENT),
            dolTilgangsenhet
        );
    }

    private record ExcelRows(
        String navident,
        String etternavn,
        String fornavn,
        String mellomnavn,
        String sektor,
        String orgId,
        String agressoId,
        String orgNavn,
        String fom,
        String jobbtelefon,
        String privatTelefon,
        String epost,
        String sluttdato,
        String tilgangsenhet,
        String dolTilgangsenhet
    ) {}
}
