package ru.cyberc3dr.scalaapp.command

import ru.cyberc3dr.scalaapp.errors.{ExecutionError, ParsingError}

/** Разбор аргументов ввода в команду. */
trait CommandParser:
  def parse(args: StrBuffer): Either[ParsingError, Command]

/** Исполнение разобранной команды. */
trait CommandExecutor:
  def execute(command: Command, ctx: CommandContext): Either[ExecutionError, CommandSignal]

/** Результат выполнения команды. */
sealed trait CommandSignal

/** Текст для пользователя; при appendToReport он дописывается в отчёт. */
final case class CommandResult(text: String, appendToReport: Boolean = false) extends CommandSignal

/** Сигнал продолжения работы (ничего не делать). */
case object ContinueSignal extends CommandSignal

/** Сигнал завершения работы. */
case object ExitSignal extends CommandSignal

/** Обработчик сохрани репорт, пожалуйста */
case class SaveReportSignal(filePath: String) extends CommandSignal

/** Составные части команды, спецификация */
final case class CommandSpec(
  name: String,
  usage: String,
  description: String = "",
  aliases: Seq[String] = Seq.empty,
  parser: CommandParser,
  executor: CommandExecutor
):

  def matches(token: String): Boolean =
    name.equalsIgnoreCase(token) || aliases.contains(token.toLowerCase)

/** Контекст исполнения */
case class CommandContext(reportBuffer: ReportBuffer)
