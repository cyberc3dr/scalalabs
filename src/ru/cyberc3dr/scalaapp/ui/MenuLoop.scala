package ru.cyberc3dr.scalaapp.ui

import ru.cyberc3dr.scalaapp.command.*
import ru.cyberc3dr.scalaapp.errors.*
import ru.cyberc3dr.scalaapp.ui.UI
import ru.cyberc3dr.scalaapp.utils.{EnvironmentChecker, Logging}

import java.io.{File, FileWriter, PrintWriter}
import scala.util.Try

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
      case Right(SaveReportSignal(filePath)) => saveReport(filePath)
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

  private def saveReport(filePath: String): IO[CommandSignal] =
    for
      content <- reportBuffer.getContent
      signal <- if content.isEmpty then
        ui.writeError(ReportEmpty.format).map(_ => ContinueSignal)
      else doWriteReport(filePath, content)
    yield signal

  private def doWriteReport(filePath: String, content: String): IO[CommandSignal] =
    for
      writeResult <- writeReportToFile(filePath, content)
      res <- handleWriteResult(filePath, writeResult)
    yield res

  private def handleWriteResult(filePath: String, result: Either[ExecutionError, Unit]): IO[CommandSignal] =
    result match
      case Left(error) =>
        ui.writeError(error.format).map(_ => ContinueSignal)
      case Right(_) =>
        for
          _ <- reportBuffer.clear()
          _ <- IO(() => Logging.info(s"Отчет сохранен: $filePath"))
          _ <- ui.writeLine(s"Отчет сохранен: $filePath")
        yield ContinueSignal

  private def writeReportToFile(filePath: String, content: String): IO[Either[ExecutionError, Unit]] =
    IO(() =>
      Try {
        val file = File(filePath)
        Option(file.getParentFile).foreach(_.mkdirs())
        val writer = PrintWriter(FileWriter(file))
        try writer.write(content)
        finally writer.close()
      }.toEither.left.map(e => IoFailure(filePath, e.getMessage))
    )

end MenuLoop
