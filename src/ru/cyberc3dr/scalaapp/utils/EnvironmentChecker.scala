package ru.cyberc3dr.scalaapp.utils

import ru.cyberc3dr.scalaapp.errors.{ExecutionError, PlatformNotSupported, UnknownUtility, UtilityUnavailable, format}
import ru.cyberc3dr.scalaapp.ui.{IO, UI}

import scala.sys.process.{ProcessLogger, stringToProcess}

/** Результат проверки одной системной утилиты */
case class UtilityCheck(name: String, available: Boolean)

/** Отчёт о проверке окружения. */
case class EnvironmentReport(checks: List[UtilityCheck]):
  def available: List[UtilityCheck] = checks.filter(_.available)
  def missing: List[UtilityCheck] = checks.filterNot(_.available)

object EnvironmentChecker:

  private val cmds = List("ifconfig", "route", "ping", "nslookup", "dig", "traceroute", "curl")

  private var report: Option[EnvironmentReport] = None

  def doCheck(ui: UI): IO[Unit] =
    for
      result <- check()
      _ <- result match
        case Left(error) => ui.writeError(error.format)
        case Right(report) =>
          for
            _ <- printReport(report, ui)
            _ <- IO(() => Logging.debug(s"Проверка утилит завершена: available=${report.available.size}, missing=${report.missing.size}"))
          yield ()
    yield ()

  /** Полная проверка */
  def check(): IO[Either[ExecutionError, EnvironmentReport]] =
    IO(() => {
      val os = System.getProperty("os.name").toLowerCase
      if !os.contains("mac") then Left(PlatformNotSupported(os))
      else
        val checks = cmds.map { cmd =>
          val isAvailable = s"which $cmd".!(ProcessLogger(_ => ())) == 0
          UtilityCheck(cmd, isAvailable)
        }
        val value = EnvironmentReport(checks)
        report = Some(value)
        Right(value)
    })

  def printReport(value: EnvironmentReport, ui: UI): IO[Unit] =
    ui.writeLine(formatReport(value))

  private def formatReport(value: EnvironmentReport): String =
    val checksBlock = value.checks
      .map { check =>
        val status = if check.available then "[+]" else "[-]"
        s"$status ${check.name}"
      }
      .mkString("\n")

    val missingBlock = value.missing
      .map { check =>
        s"Проверка ${checkName(check.name)} будет недоступна:\nутилита ${check.name} не найдена.\n"
      }
      .mkString("\n")

    Seq(
      "Проверка системных утилит:\n",
      checksBlock,
      "",
      missingBlock
    ).filter(_.nonEmpty).mkString("\n")

  private def checkName(cmd: String): String = cmd match
    case "traceroute" => "маршрута"
    case "dig" | "nslookup" => "DNS"
    case "curl" => "HTTP"
    case "ping" => "доступности"
    case "ifconfig" | "route" => "сетевых интерфейсов"
    case _ => cmd

  def isAvailable(cmd: String): Either[ExecutionError, Boolean] =
    report match
      case None => Left(UnknownUtility(cmd))
      case Some(value) =>
        value.checks.find(_.name == cmd) match
          case Some(check) => Right(check.available)
          case None => Left(UnknownUtility(cmd))

  def requireAvailable(cmd: String): Either[ExecutionError, Unit] =
    isAvailable(cmd).flatMap {
      case true => Right(())
      case false => Left(UtilityUnavailable(cmd))
    }
