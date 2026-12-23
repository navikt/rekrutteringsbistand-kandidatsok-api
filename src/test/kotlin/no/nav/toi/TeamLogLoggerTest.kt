package no.nav.toi

import ch.qos.logback.classic.Level
import ch.qos.logback.classic.Logger
import ch.qos.logback.classic.LoggerContext
import ch.qos.logback.classic.joran.JoranConfigurator
import ch.qos.logback.classic.spi.ILoggingEvent
import ch.qos.logback.classic.spi.ThrowableProxy
import ch.qos.logback.core.model.AppenderModel
import ch.qos.logback.core.model.IncludeModel
import ch.qos.logback.core.model.Model
import ch.qos.logback.core.read.ListAppender
import no.nav.toi.logging.TeamLogLogger
import org.assertj.core.api.Assertions.assertThat
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.io.File

class TeamLogLoggerTest {
    private val kontekst = LoggerContext()
    private val logg = kontekst.getLogger(javaClass)
    private val teamlogg = TeamLogLogger(logg)

    @BeforeEach
    fun lastProduksjonsfiltre() {
        val konfigurasjon = object : JoranConfigurator() {
            override fun processModel(model: Model) {
                // Utelat auditloggen og behold filtrene uten å skrive til konsoll eller nettverk.
                model.subModels.removeIf { it is IncludeModel }
                model.subModels.filterIsInstance<AppenderModel>().forEach { appender ->
                    appender.className = ListAppender::class.java.name
                    appender.subModels.removeIf { it.tag != "filter" }
                }
                super.processModel(model)
            }
        }
        konfigurasjon.context = kontekst
        konfigurasjon.doConfigure(File("logback.xml"))
    }

    @AfterEach
    fun stoppKontekst() = kontekst.stop()

    @Test
    fun `info, warn og error går bare til teamloggen`() {
        teamlogg.info("informasjon")
        teamlogg.warn("advarsel")
        teamlogg.error("feil")

        sjekkTeamlogg()
    }

    @Test
    fun `info, warn og error med unntak bevarer unntaket i teamloggen`() {
        val unntak = IllegalStateException("testfeil")
        teamlogg.info("informasjon", unntak)
        teamlogg.warn("advarsel", unntak)
        teamlogg.error("feil", unntak)

        sjekkTeamlogg(unntak)
    }

    @Test
    fun `vanlige meldinger går bare til konsollen etter et kall til teamloggen`() {
        teamlogg.info("teammelding")
        logg.info("vanlig melding")

        assertThat(meldinger("loggIJsonFormatTilKibana").map { it.formattedMessage }).containsExactly("vanlig melding")
        assertThat(meldinger("team-logs").map { it.formattedMessage }).containsExactly("teammelding")
    }

    private fun sjekkTeamlogg(unntak: Throwable? = null) {
        assertThat(meldinger("loggIJsonFormatTilKibana")).isEmpty()
        val hendelser = meldinger("team-logs")
        assertThat(hendelser.map { it.level to it.formattedMessage }).containsExactly(
            Level.INFO to "informasjon",
            Level.WARN to "advarsel",
            Level.ERROR to "feil"
        )
        hendelser.forEach { hendelse ->
            assertThat(hendelse.markerList.map { it.name }).containsExactly("TEAM_LOGS")
            assertThat((hendelse.throwableProxy as ThrowableProxy?)?.throwable).isSameAs(unntak)
        }
    }

    private fun meldinger(navn: String): List<ILoggingEvent> {
        val root = kontekst.getLogger(Logger.ROOT_LOGGER_NAME)
        return (root.getAppender(navn) as ListAppender<ILoggingEvent>).list
    }
}
