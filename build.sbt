ThisBuild / scalaVersion := "2.13.18"

lazy val root = (project in file("."))
  .settings(
    name := "cardsignal-bloom-filter"
  )
libraryDependencies ++= Seq(
  "org.apache.spark" %% "spark-sketch" % "4.2.0",
  "com.lihaoyi" %% "ujson" % "3.3.0"
)

Compile / packageBin / mappings += (baseDirectory.value / "data" / "blocked_cards_reference.json") -> "cardsignal/bloom/blocked_cards_reference.json"
libraryDependencies += "org.openjdk.jol" % "jol-core" % "0.17"