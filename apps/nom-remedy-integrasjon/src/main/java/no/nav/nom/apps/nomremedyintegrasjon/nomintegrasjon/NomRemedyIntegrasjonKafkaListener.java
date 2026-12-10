package no.nav.nom.apps.nomremedyintegrasjon.nomintegrasjon;

import io.getunleash.Unleash;
import lombok.extern.slf4j.Slf4j;
import no.nav.nom.apps.nomremedyintegrasjon.nomintegrasjon.repository.aggregatestate.AggregateState;
import no.nav.nom.apps.nomremedyintegrasjon.nomintegrasjon.repository.aggregatestate.AggregateStateRepository;
import no.nav.nom.contract.nom.state.OrgtilknytningState;
import no.nav.nom.contract.nom.state.RessursState;
import no.nav.nom.libs.state.orgtilknytning.NomStateOrgtilknytningListener;
import no.nav.nom.libs.state.ressurs.NomStateRessursListener;
import no.nav.nom.libs.state.ressurs.mastered.MasteredRessursStateRepository;
import no.nav.nom.libs.state.ressurs.mastered.NomStateMasteredRessursListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.KafkaListenerEndpointRegistry;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

@Slf4j
@Service
public class NomRemedyIntegrasjonKafkaListener {
    private final NomStateRessursListener nomStateRessursListener;
    private final NomStateOrgtilknytningListener nomStateOrgtilknytningListener;
    private final NomStateMasteredRessursListener nomStateMasteredRessursListener;
    private final KafkaListenerEndpointRegistry registry;
    private final MasteredRessursStateRepository masteredRessursStateRepository;
    private final AggregateStateRepository aggregateStateRepository;
    private final Unleash unleash;

    private static final String PAUSE_TOGGLE = "nom.remedy-integrasjon.pause-innlesing-av-state";
    private final Set<String> startedListeners = new HashSet<>();

    @Value("${app.kafka.ressurs.auto-startup}")
    private boolean ressursAutoStartup;

    @Value("${app.kafka.orgtilknytning.auto-startup}")
    private boolean orgtilknytningAutoStartup;

    public NomRemedyIntegrasjonKafkaListener(
        NomStateRessursListener nomStateRessursListener,
        NomStateOrgtilknytningListener nomStateOrgtilknytningListener,
        NomStateMasteredRessursListener nomStateMasteredRessursListener,
        KafkaListenerEndpointRegistry registry,
        MasteredRessursStateRepository masteredRessursStateRepository,
        AggregateStateRepository aggregateStateRepository,
        Unleash unleash
    ) {
        this.nomStateRessursListener = nomStateRessursListener;
        this.nomStateOrgtilknytningListener = nomStateOrgtilknytningListener;
        this.nomStateMasteredRessursListener = nomStateMasteredRessursListener;
        this.registry = registry;
        this.masteredRessursStateRepository = masteredRessursStateRepository;
        this.aggregateStateRepository = aggregateStateRepository;
        this.unleash = unleash;
    }

    @Scheduled(fixedDelay = 1_000)
    void updateListeners() {
        boolean pause = unleash.isEnabled(PAUSE_TOGGLE, true) || !isInitialStateReady();
        log.debug("Unleash-toggle: {}, isInitialStateReady {}, Pause {}", unleash.isEnabled(PAUSE_TOGGLE, true), isInitialStateReady(), pause);

        updateListener("remedy-ressurs-state", ressursAutoStartup, pause);
        updateListener("remedy-orgtilknytning-state", orgtilknytningAutoStartup, pause);
    }

    private void updateListener(String id, boolean autoStartup, boolean pause) {
        if (!autoStartup) {
            return;
        }

        var container = Objects.requireNonNull(registry.getListenerContainer(id), id);

        if (!pause && !startedListeners.contains(id)) {
            container.start();
            startedListeners.add(id);
            return;
        }

        if (!container.isRunning() || container.isPauseRequested() == pause) {
            return;
        }

        if (pause) {
            container.pause();
        } else {
            container.resume();
        }
    }

    @KafkaListener(
        id = "remedy-ressurs-state",
        topics = "${app.kafka.ressurs.state-topic}",
        autoStartup = "false",
        containerFactory = "nomRessursStateKafkaListenerContainerFactory",
        idIsGroup = false
    )
    public void ressursStateListener(RessursState ressursState, @Header(KafkaHeaders.RECEIVED_KEY) String key) {
        log.info("Logget ressursStateFid: {}", key);
        var navident = ressursState.navident();
        if (isNomMastered(navident)) {
            log.info("Logget mastered ressursStateFid: {}", key);
            var allRowsByStateFid = aggregateStateRepository.findByStateFid(ressursState.fid());
            if (allRowsByStateFid.isEmpty()) {
                aggregateStateRepository.save(AggregateState.builder()
                    .navident(navident)
                    .createdAt(LocalDateTime.now())
                    .stateFid(ressursState.fid())
                    .stateType(ressursState.getClass().getSimpleName())
                    .masseflyttetFraFid(null)
                    .masseflytting(false)
                    .build());
            } else {
                aggregateStateRepository.save(allRowsByStateFid.getFirst().toBuilder().delayedUntil(null).build());
            }
        }
    }

    @KafkaListener(
        id = "remedy-orgtilknytning-state",
        topics = "${app.kafka.orgtilknytning.state-topic}",
        autoStartup = "false",
        containerFactory = "nomOrgtilknytningStateKafkaListenerContainerFactory",
        idIsGroup = false
    )
    public void orgtilknytningStateListener(OrgtilknytningState orgtilknytningState, @Header(KafkaHeaders.RECEIVED_KEY) String key) {
        log.info("Logget orgtilknytningStateFid: {}", key);
        var navident = orgtilknytningState.navident();
        if (isNomMastered(navident) && orgtilknytningState.erDagligOppfolging()) {
            log.info("Logget mastered orgtilknytningStateFid: {}", key);
            var masseflyttetFraFid = orgtilknytningState.masseflyttetFraFid();
            var stateFid = orgtilknytningState.fid();
            var allRowsByNavidentAndMasseflyttetFraFid = aggregateStateRepository.findAggregateStatesByStateFidAndMasseflyttetFraFid(stateFid, masseflyttetFraFid);
            if (allRowsByNavidentAndMasseflyttetFraFid.isEmpty()) {
                aggregateStateRepository.save(AggregateState.builder()
                    .navident(navident)
                    .createdAt(LocalDateTime.now())
                    .stateFid(stateFid)
                    .stateType(orgtilknytningState.getClass().getSimpleName())
                    .masseflyttetFraFid(masseflyttetFraFid)
                    .masseflytting(orgtilknytningState.masseflyttetFraFid() != null)
                    .build());
            } else {
                aggregateStateRepository.save(allRowsByNavidentAndMasseflyttetFraFid.getFirst().toBuilder().delayedUntil(null).build());
            }
        }
    }

    private boolean isNomMastered(String navident) {
        return masteredRessursStateRepository.isMastered(navident);
    }

    private boolean isInitialStateReady() {
        return nomStateRessursListener.hasReadToEndOnStartup()
            && nomStateOrgtilknytningListener.hasReadToEndOnStartup()
            && nomStateMasteredRessursListener.hasReadToEndOnStartup();
    }
}
