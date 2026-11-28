package ru.cyberc3dr.scalaapp.command

import ru.cyberc3dr.scalaapp.ui.IO

class ReportBuffer:
  private val builder = StringBuilder()

  def append(text: String): IO[Unit] =
    IO(() => builder.append(text))

  def appendLine(text: String): IO[Unit] =
    IO(() => builder.append(text).append("\n"))

  def getContent: IO[String] = IO(() => builder.toString())

  def clear(): IO[Unit] = IO(() => builder.clear())

end ReportBuffer