package de.dnpm.dip.model


import java.time.{
  LocalDate,
  YearMonth
}
import java.time.temporal.ChronoUnit
import ChronoUnit.YEARS
import scala.util.chaining._
import de.dnpm.dip.coding.Coding
import play.api.libs.json.{
  Json,
  Reads,
  OFormat,
  OWrites
}


final case class Patient
(
  id: Id[Patient],
  gender: Coding[Gender.Value],
  birthDate: YearMonth,
  dateOfDeath: Option[LocalDate],
  managingSite: Option[Coding[Site]],
  healthInsurance: Patient.Insurance,
  address: Option[Address]
)
{

  def ageOnDate(
    date: LocalDate,
    ch: ChronoUnit = YEARS
  ): Age = {

    // Use the minimum of date of death (if defined) and given date as 'reference date',
    // as the age of Patient who died before the given date is defined by his date of death
    val refDate =
      dateOfDeath
        .map(Ordering[LocalDate].min(_,date))
        .getOrElse(date)

    Age(
      ch.between(birthDate,refDate).toDouble,
      UnitOfTime.of(ch)
    )
  }

  def ageIn(ch: ChronoUnit): Age =
    ageOnDate(dateOfDeath.getOrElse(LocalDate.now),ch)

  def ageIn(t: UnitOfTime): Age =
    ageIn(UnitOfTime.chronoUnit(t))

  def age: Age =
    ageIn(YEARS)


  lazy val vitalStatus: Coding[VitalStatus.Value] =
    dateOfDeath
      .map(_ => VitalStatus.Deceased)
      .getOrElse(VitalStatus.Alive)
      .pipe(Coding(_))

}


object Patient
{

  final case class Insurance
  (
    `type`: Coding[HealthInsurance.Type.Value],
    reference: Option[Reference[HealthInsurance]]
  )


  implicit val formatInsurance: OFormat[Insurance] =
    Json.format[Insurance]

    
  private[model] implicit val tolerantReadsBirthDate: Reads[YearMonth] =
    de.dnpm.dip.util.json.readsYearMonth orElse Reads.of[LocalDate].map(YearMonth.from)
      
  import de.dnpm.dip.util.json.writesYearMonth


  private[model] val tolerantReadsLocalDate: Reads[LocalDate] =
    Reads.of[LocalDate] orElse de.dnpm.dip.util.json.readsYearMonth.map(_.atEndOfMonth)

  implicit val reads: Reads[Patient] = {

    // Bring a tolerantReadsLocalDate into scope here for the Reads[Patient] derivation,
    // in order to be backwards compatible with Patient objects having only yyyy-MM dateOfDeath
    implicit val readsDateOfDeath = tolerantReadsLocalDate

    Json.reads[Patient]
  }  

  implicit val writes: OWrites[Patient] = {

    val w = Json.writes[Patient]

    OWrites[Patient](
      pat =>
        w.writes(pat) +
          ("age"         -> Json.toJson(pat.age)) +
          ("vitalStatus" -> Json.toJson(pat.vitalStatus))
    )
  }

}
