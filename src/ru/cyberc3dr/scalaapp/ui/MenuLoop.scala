package ru.cyberc3dr.scalaapp.ui

import ru.cyberc3dr.scalaapp.command.*
import ru.cyberc3dr.scalaapp.ui.UI
import ru.cyberc3dr.scalaapp.utils.{EnvironmentChecker, Logging}
import ru.cyberc3dr.scalaapp.errors.{ExecutionError, Internal, InvalidArgument, MissingArgument, ParsingError, UnknownCommand}
import ru.cyberc3dr.scalaapp.errors.format

import scala.annotation.tailrec
import scala.util.{Failure, Success, Try}

final class MenuLoop(ui: UI, reportBuffer: ReportBuffer):

  def run(): IO[Unit] =
    for
      _ <- EnvironmentChecker.doCheck(ui)
      _ <- ui.writeLine("Command line interface started.")
      _ <- loop()
    yield ()

  def loop(): IO[Unit] =
    for
      line <- ui.readLine()
      continue <- processInput(line)
      _ <- if continue then loop() else IO.unit
    yield ()

  // returns if our loop should continue
  def processInput(input: Option[String]) : IO[Boolean] =
    input match
      case None => IO.pure(true)
      case Some(line) if line.trim.isEmpty => IO.pure(true)
      case Some(line) =>
        for
          signal <- handle(line)
        yield signal != ExitSignal

  // Да ладно мы дошли до обработки строки
  private def handle(line: String): IO[CommandSignal] =
    val tokens = line.trim.split("\\s+")
    for
      name = tokens.head
      args = StrBuffer(tokens.tail)
      lookup = CommandRegistry.findByName(name)
      result <- handleParseResult(lookup, args)
    yield result

  private def handleParseResult(lookup: Either[UnknownCommand, CommandSpec], args: StrBuffer) : IO[CommandSignal] =
    lookup match
      case Left(UnknownCommand(name)) => handleUnknownCommand(name)
      case Right(spec) => spec.parser.parse(args) match
        case Left(error) => handleParseError(error, spec)
        case Right(command) => executeCommand(command, spec)

  private def handleUnknownCommand(name: String): IO[CommandSignal] =
    for
      _ <- ui.writeError(s"Неизвестная команда: $name. Введите help для списка команд.")
    yield ContinueSignal

  private def handleParseError(error: ParsingError, spec: CommandSpec): IO[CommandSignal] =
    for
      _ <- ui.writeError(error.format)
      _ <- ui.writeLine(spec.usage)
    yield ContinueSignal

  private def executeCommand(command: Command, spec: CommandSpec): IO[CommandSignal] =
    for
      execution <- runExecutorSafe(command, spec)
      signal <- handleExecutionResult(execution)
    yield signal

  private def runExecutorSafe(command: Command, spec: CommandSpec): IO[Either[ExecutionError, CommandSignal]] =
    IO(() =>
      for
        executionResult <- Try(spec.executor.execute(command, CommandContext(reportBuffer)))
          .toEither
          .left.map(e => Internal(s"команда '${spec.name}': ${e.getClass.getSimpleName}: ${e.getMessage}"))

        signal <- executionResult
      yield signal
    )

  private def handleExecutionResult(result: Either[ExecutionError, CommandSignal]) : IO[CommandSignal] =
    result match
      case Left(error) => ui.writeError(error.format).map(_ => ContinueSignal)
      case Right(ExitSignal) => ui.writeLine("Выключение...").map(_ => ExitSignal)
      case Right(res @ CommandResult(text, appendToReport)) =>
        for
          _ <- ui.writeLine(text)
          _ <- appendToReportIfNeeded(text, appendToReport)
        yield res
      case Right(ContinueSignal) => IO.pure(ContinueSignal)

  private def appendToReportIfNeeded(text: String, append: Boolean) : IO[Unit] =
    if append then
      for
        _ <- reportBuffer.appendLine(text)
        _ <- reportBuffer.appendLine("")
      yield ()
    else IO.unit

end MenuLoop
