package ru.cyberc3dr.scalaapp.command

import ru.cyberc3dr.scalaapp.App
import ru.cyberc3dr.scalaapp.errors.{ConfigNotLoaded, ExecutionError, Internal, ParsingError}

import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object ReportParser extends CommandParser:
  def parse(args: StrBuffer): Either[ParsingError, Command] =
    Right(ReportCommand(if args.hasNext then Some(args.getRemaining) else None))

object ReportExecutor extends CommandExecutor:

  def execute(command: Command, ctx: CommandContext): Either[ExecutionError, CommandSignal] =
    command match
      case ReportCommand(fileName) =>
        App.config match
          case None => Left(ConfigNotLoaded)
          case Some(config) =>
            val name = fileName.getOrElse {
              val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"))
              s"report_$timestamp.txt"
            }
            val filePath = s"${config.reportDirectory}${File.separator}$name"
            Right(SaveReportSignal(filePath))

      case _ => Left(Internal("ReportExecutor получил чужую команду"))