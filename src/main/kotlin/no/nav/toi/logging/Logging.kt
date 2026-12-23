package no.nav.toi.logging

import no.nav.common.audit_log.cef.AuthorizationDecision
import no.nav.common.audit_log.cef.CefMessage
import no.nav.common.audit_log.cef.CefMessageEvent
import no.nav.common.audit_log.log.AuditLogger
import no.nav.common.audit_log.log.AuditLoggerImpl
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import org.slf4j.MarkerFactory

@Suppress("unused")
val Any.log: Logger
    get() = LoggerFactory.getLogger(this::class.java)


/**
 * Brukes i Kotlin-kode som ikke er inne i en klasse, typisk i en "top level function".
 *
 * Kalles fra den filen du ønsker å logge i slik:
 * ```
 * import no.nav.toi.logging.noClassLogger
 * private val log = noClassLogger()
 * fun myToplevelFunction() {
 *     log.info("yada yada yada")
 *     ...
 * }
 * ```
 *
 * @return En Logger med samme navn som Kotlin-filen du logger fra, prefikset med pakkenavn.
 */
@Suppress("unused")
fun noClassLogger(): Logger {
    val callerClassName = Throwable().stackTrace[1].className
    return LoggerFactory.getLogger(callerClassName)
}


/**
 * Forutsetter at appen bruker en logback.xml-fil med filter slik:
 * ```
 * <?xml version="1.0" encoding="UTF-8"?>
 * <configuration>
 *     <include resource="no/nav/common/audit_log/logback-naudit.xml"/>
 *     <appender name="STDOUT_JSON" class="ch.qos.logback.core.ConsoleAppender">
 *         <encoder class="net.logstash.logback.encoder.LogstashEncoder" />
 *         <filter class="ch.qos.logback.core.filter.EvaluatorFilter">
 *             <evaluator class="ch.qos.logback.classic.boolex.OnMarkerEvaluator">
 *                 <marker>TEAM_LOGS</marker>
 *             </evaluator>
 *             <OnMatch>DENY</OnMatch>
 *             <OnMismatch>ACCEPT</OnMismatch>
 *         </filter>
 *     </appender>
 *
 *     <appender name="team-logs" class="net.logstash.logback.appender.LogstashTcpSocketAppender">
 *         <destination>team-logs.nais-system:5170</destination>
 *         <encoder class="net.logstash.logback.encoder.LogstashEncoder">
 *             <customFields>{"google_cloud_project":"${GOOGLE_CLOUD_PROJECT}","nais_namespace_name":"${NAIS_NAMESPACE}","nais_pod_name":"${HOSTNAME}","nais_container_name":"${NAIS_APP_NAME}"}</customFields>
 *             <includeContext>false</includeContext>
 *         </encoder>
 *         <filter class="ch.qos.logback.core.filter.EvaluatorFilter">
 *             <evaluator class="ch.qos.logback.classic.boolex.OnMarkerEvaluator">
 *                 <marker>TEAM_LOGS</marker>
 *             </evaluator>
 *             <OnMatch>ACCEPT</OnMatch>
 *             <OnMismatch>DENY</OnMismatch>
 *         </filter>
 *     </appender>
 *
 *     <root level="INFO">
 *         <appender-ref ref="STDOUT_JSON"/>
 *         <appender-ref ref="team-logs" />
 *     </root>
 * </configuration>
 *
 * ```
 */
@Suppress("unused")
class TeamLogLogger(private val l: Logger) {
    private val m = MarkerFactory.getMarker("TEAM_LOGS")

    fun info(msg: String) {
        l.info(m, msg)
    }

    fun info(msg: String, t: Throwable) {
        l.info(m, msg, t)
    }

    fun warn(msg: String) {
        l.warn(m, msg)
    }

    fun warn(msg: String, t: Throwable) {
        l.warn(m, msg, t)
    }

    fun error(msg: String) {
        l.error(m, msg)
    }

    fun error(msg: String, t: Throwable) {
        l.error(m, msg, t)
    }
}


object AuditLogg {
    private val auditLogger: AuditLogger = AuditLoggerImpl()

    fun loggOppslagCv(userid: String, navIdent: String, permit: Boolean) {
        logCefMessage(
            navIdent = navIdent,
            userid = userid,
            msg = "NAV-ansatt har åpnet CV'en til bruker",
            authorizationDecision = if (permit) AuthorizationDecision.PERMIT else AuthorizationDecision.DENY
        )
    }

    fun loggOppslagKandidatsammendrag(userid: String, navIdent: String, permit: Boolean) {
        logCefMessage(
            navIdent = navIdent,
            userid = userid,
            msg = "NAV-ansatt har sett kontaktinformasjon og informasjon om veileder fra brukers CV",
            authorizationDecision = if (permit) AuthorizationDecision.PERMIT else AuthorizationDecision.DENY
        )
    }

    fun loggOppslagKandidatStillingssøk(userid: String, navIdent: String, permit: Boolean) {
        logCefMessage(
            navIdent = navIdent,
            userid = userid,
            msg = "NAV-ansatt har sett etter stilling for kandidat, med jobbprofil fra brukers CV",
            authorizationDecision = if (permit) AuthorizationDecision.PERMIT else AuthorizationDecision.DENY
        )
    }

    fun loggOppslagNavn(userid: String, navIdent: String) {
        logCefMessage(
            navIdent = navIdent,
            userid = userid,
            msg = "NAV-ansatt har hentet navn til bruker basert på fødselsnummer"
        )
    }

    private fun logCefMessage(
        navIdent: String,
        userid: String,
        msg: String,
        authorizationDecision: AuthorizationDecision = AuthorizationDecision.PERMIT
    ) {
        val message = CefMessage.builder()
            .applicationName("Rekrutteringsbistand")
            .loggerName("rekrutteringsbistand-kandidatsok-api")
            .event(CefMessageEvent.ACCESS)
            .name("Sporingslogg")
            .authorizationDecision(authorizationDecision)
            .sourceUserId(navIdent)
            .destinationUserId(userid)
            .timeEnded(System.currentTimeMillis())
            .extension("msg", msg)
            .build()

        val ekstraSpaceSidenAuditloggerInnimellomKutterSisteTegn = " "
        auditLogger.log("$message" + ekstraSpaceSidenAuditloggerInnimellomKutterSisteTegn)
    }

    fun loggSpesifiktKandidatsøk(userid: String, navIdent: String, fikkTreff: Boolean) {
        logCefMessage(
            navIdent = navIdent,
            userid = userid,
            msg = "NAV-ansatt har gjort spesifikt kandidatsøk på brukeren",
            authorizationDecision = if (fikkTreff) AuthorizationDecision.PERMIT else AuthorizationDecision.DENY
        )
    }

    fun loggGenereltKandidatsøk(fritekst: String?, navIdent: String) {
        logCefMessage(
            navIdent = navIdent,
            userid = "",
            msg = "NAV-ansatt har gjort generelt kandidatsøk" +
                    (fritekst?.let { " med fritekst $it" } ?: ""),
            authorizationDecision = AuthorizationDecision.PERMIT
        )
    }

    fun loggOppslagHullICv(userid: String, navIdent: String, permit: Boolean) {
        logCefMessage(
            navIdent = navIdent,
            userid = userid,
            msg = "NAV-ansatt har sjekket om bruker har hull i CV",
            authorizationDecision = if (permit) AuthorizationDecision.PERMIT else AuthorizationDecision.DENY
        )
    }

}
