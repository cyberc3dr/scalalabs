package ru.cyberc3dr.scalaapp.command

import ru.cyberc3dr.scalaapp.ui.IO

class ReportBuffer:
  private val builder = StringBuilder()

  def append(text: String): IO[Unit] =
    IO(() => builder.append(text))

  def appendLine(text: String): IO[Unit] =
    IO(() => builder.append(text).append("\n"))

  def getContent: String = builder.toString()

  def clear(): Unit = builder.clear()

end ReportBuffer