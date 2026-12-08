ThisBuild / scalaVersion := "2.13.18"

lazy val root = (project in file("."))
  .settings(
    name := "cardsignal-bloom-filter"
  )
libraryDependencies ++= Seq(
  "com.google.guava" % "guava" % "33.4.8-jre",
  "com.lihaoyi" %% "ujson" % "3.3.0"
)

Compile / packageBin / mappings += (baseDirectory.value / "data" / "blocked_cards_reference.json") -> "cardsignal/bloom/blocked_cards_reference.json"