package ru.cyberc3dr.scalaapp.ui

case class IO[X](run: () => X):

  def map[Y](f: X => Y): IO[Y] =
    IO(() => f(run()))

  def flatMap[Y](f: X => IO[Y]): IO[Y] =
    IO(() => f(run()).run())

object IO:
  def pure[X](value: X): IO[X] =
    IO(() => value)

  val unit: IO[Unit] =
    pure(())