package uk.gov.nationalarchives.tdr.schemautils

import com.fasterxml.jackson.databind.ObjectMapper
import io.circe.generic.auto._
import io.circe.jawn.decode
import org.scalatest.matchers.should.Matchers._
import org.scalatest.wordspec.AnyWordSpec
import uk.gov.nationalarchives.tdr.schemautils.ConfigUtils.{AlternateKeys, Config, ConfigItem}

import scala.io.Source
import scala.util.Using

class ConfigUtilsSpec extends AnyWordSpec {

  private val configResource = ConfigUtils.mapToMetadataEnvironmentFile("config-schema/config.json")
  private val witnessOverride = configResource == "config-schema/TDRD-1891-config.json"
  private val nodeSchema = Using(Source.fromResource(configResource))(_.mkString)
  private val mapper = new ObjectMapper()
  private val configData = mapper.readTree(nodeSchema.get).toPrettyString
  private val configItems = decode[Config](configData).getOrElse(Config(List.empty[ConfigItem])).configItems
  private val propertyKeys = configItems.map(_.key)


  "config.json" should {
    "contain the correct number of properties" in {
      propertyKeys.size should equal(if (witnessOverride) 53 else 51)
    }

    "not contain duplicate properties" in {
      val numberOfProperties = propertyKeys.size
      numberOfProperties shouldNot equal(0)
      numberOfProperties should equal(propertyKeys.toSet.size)
    }

    "only reference properties from base schema" in {
      val baseSchemaPathPropertiesPath = "classpath:/metadata-schema/baseSchema.schema.json#/properties"
      case class BaseSchemaRef(key: String, $ref: String)
      case class BaseSchemaReferences(configItems: List[BaseSchemaRef])
      val items = decode[BaseSchemaReferences](configData).getOrElse(BaseSchemaReferences(List.empty[BaseSchemaRef]))
      items.configItems.size shouldNot equal(0)
      items.configItems.foreach(
        i => i.$ref should equal(s"$baseSchemaPathPropertiesPath/${i.key}"))
    }
  }

  "HeaderSource" should {
    "expose the expected hardcoded header sources" in {
      ConfigUtils.HeaderSource.values.map(_.jsonFieldName) shouldBe List(
        "droidHeader",
        "fclExport",
        "hardDriveHeader",
        "networkDriveHeader",
        "sharePointTag",
        "tdrBagitExportHeader",
        "tdrDataLoadHeader",
        "tdrFileHeader"
      )
    }
  }

  "ConfigUtils" should {
    "return semi-colon as 'ARRAY_SPLIT_CHAR'" in {
      ConfigUtils.ARRAY_SPLIT_CHAR shouldBe ";"
    }
  }

  "ConfigUtils should load configuration and provide an inputToPropertyMapper method that" should {
    "give the base Schema property for a domain key" in {
      val metadataConfiguration = ConfigUtils.loadConfiguration
      val tdrFileHeaderMapper = metadataConfiguration.inputToPropertyMapper("tdrFileHeader")
      tdrFileHeaderMapper("former reference") shouldBe "former_reference_department"
      tdrFileHeaderMapper("alternate filename") shouldBe "title_alternate"
      metadataConfiguration.inputToPropertyMapper("tdrDataLoadHeader")("former_reference_department") shouldBe "former_reference_department"
      metadataConfiguration.inputToPropertyMapper("tdrDataLoadHeader")("DescriptionClosed") shouldBe "description_closed"
    }
  }

  "ConfigUtils should load configuration and provide a propertyToOutputMapper method that" should {
    "give the domain key for a given property" in {
      val metadataConfiguration = ConfigUtils.loadConfiguration
      metadataConfiguration.propertyToOutputMapper("tdrFileHeader")("former_reference_department") shouldBe "former reference"
      metadataConfiguration.propertyToOutputMapper("tdrDataLoadHeader")("date_last_modified") shouldBe "ClientSideFileLastModifiedDate"
      metadataConfiguration.propertyToOutputMapper("tdrBagitExportHeader")("file_path") shouldBe "clientside_original_filepath"
      metadataConfiguration.propertyToOutputMapper("tdrBagitExportHeader")("file_name") shouldBe "file_name"
      metadataConfiguration.propertyToOutputMapper("sharePointTag")("date_last_modified") shouldBe "Modified"
      metadataConfiguration.propertyToOutputMapper("droidHeader")("client_side_checksum") shouldBe "SHA256_HASH"
      metadataConfiguration.propertyToOutputMapper("droidHeader")("UUID") shouldBe "UUID"
      metadataConfiguration.propertyToOutputMapper("hardDriveHeader")("client_side_checksum") shouldBe "checksum"
      metadataConfiguration.propertyToOutputMapper("hardDriveHeader")("date_last_modified") shouldBe "date_last_modified"
      metadataConfiguration.propertyToOutputMapper("networkDriveHeader")("client_side_checksum") shouldBe "checksum"
      metadataConfiguration.propertyToOutputMapper("networkDriveHeader")("file_name") shouldBe "file_name"
      metadataConfiguration.propertyToOutputMapper("fclExport")("judgment_type") shouldBe "Judgment-Type"
      metadataConfiguration.propertyToOutputMapper("expectedTDRHeader")("date_last_modified") shouldBe "true"
      metadataConfiguration.propertyToOutputMapper("expectedTDRHeader")("client_side_checksum") shouldBe "false"
      metadataConfiguration.propertyToOutputMapper("allowExport")("client_side_checksum") shouldBe "false"
      metadataConfiguration.propertyToOutputMapper("allowExport")("file_path") shouldBe "true"
      metadataConfiguration.propertyToOutputMapper("blah")("blahBlah") shouldBe "blahBlah"
    }

    "support using typed HeaderSource overloads" in {
      val metadataConfiguration = ConfigUtils.loadConfiguration

      metadataConfiguration.inputToPropertyMapper(ConfigUtils.HeaderSource.TdrFileHeader)("former reference") shouldBe "former_reference_department"
      metadataConfiguration.propertyToOutputMapper(ConfigUtils.HeaderSource.DroidHeader)("client_side_checksum") shouldBe "SHA256_HASH"
    }
  }

  "ConfigUtils should load configuration and provide a getPropertyType method that" should {
    "give the type config of a specified property" in {
      val metadataConfiguration = ConfigUtils.loadConfiguration
      metadataConfiguration.getPropertyType("file_path") shouldBe "string"
      metadataConfiguration.getPropertyType("end_date") shouldBe "date"
      metadataConfiguration.getPropertyType("end_dates") shouldBe ""
    }
  }

  "ConfigUtils should load configuration and provide a getMetadataProperties method that" should {
    "give the list of properties which has given property type" in {
      val metadataConfiguration = ConfigUtils.loadConfiguration
      metadataConfiguration.getPropertiesByPropertyType("System") shouldBe
        List("file_path", "file_name", "date_last_modified", "file_size", "UUID", "file_reference",
          "parent_reference", "file_type", "client_side_checksum", "server_side_checksum", "asset_id")
      metadataConfiguration.getPropertiesByPropertyType("Supplied") shouldBe (
        List("end_date", "description", "former_reference_department", "closure_type", "closure_start_date", "closure_period",
          "foi_exemption_code", "foi_exemption_asserted", "title_closed", "description_closed", "description_alternate", "title_alternate",
          "language", "file_name_translation", "rights_copyright", "copyright_details", "restrictions_on_use", "held_by",
          "original_identifier", "legal_status", "related_material", "judgment_type", "judgment_update", "judgment_update_type",
          "judgment_update_details", "judgment_neutral_citation", "judgment_no_neutral_citation", "judgment_reference", "evidence_provided_by",
          "date_created", "date_range", "file_name_translation_language", "start_date", "creating_body", "file_name_language", "note",
          "former_filepath_department", "catalogue_placement", "inventor", "citable_ref_prefix") ++
          (if (witnessOverride) List("witness_reference_number", "holmes_urn") else Nil))
      metadataConfiguration.getPropertiesByPropertyType("unknown") shouldBe List()
    }
  }

  "ConfigUtils should load configuration and provide a downloadProperties method that" should {
    "expose the witness field only with the TDRD-1891 override" in {
      val metadataConfiguration = ConfigUtils.loadConfiguration
      val key = "witness_reference_number"
      val review = metadataConfiguration.downloadFileDisplayProperties("MetadataReviewDetailTemplate").find(_.key == key)
      val bagit = metadataConfiguration.downloadFileDisplayProperties("BagitExportTemplate").find(_.key == key)

      metadataConfiguration.downloadFileDisplayProperties("MetadataDownloadTemplate").exists(_.key == key) shouldBe false
      if (witnessOverride) {
        metadataConfiguration.getPropertyType(key) shouldBe "string"
        metadataConfiguration.inputToPropertyMapper("tdrDataLoadHeader")("WitnessReferenceNumber") shouldBe key
        metadataConfiguration.propertyToOutputMapper("expectedTDRHeader")(key) shouldBe "true"
        review shouldBe Some(ConfigUtils.DownloadFileDisplayProperty(key, 31, true))
        bagit shouldBe Some(ConfigUtils.DownloadFileDisplayProperty(key, 45, false))
      } else {
        metadataConfiguration.getPropertyType(key) shouldBe ""
        review shouldBe None
        bagit shouldBe None
      }
    }

    "expose the holmes URN field only with the TDRD-1891 override" in {
      val metadataConfiguration = ConfigUtils.loadConfiguration
      val key = "holmes_urn"
      val review = metadataConfiguration.downloadFileDisplayProperties("MetadataReviewDetailTemplate").find(_.key == key)
      val bagit = metadataConfiguration.downloadFileDisplayProperties("BagitExportTemplate").find(_.key == key)

      metadataConfiguration.downloadFileDisplayProperties("MetadataDownloadTemplate").exists(_.key == key) shouldBe false
      if (witnessOverride) {
        metadataConfiguration.getPropertyType(key) shouldBe "string"
        metadataConfiguration.inputToPropertyMapper("tdrFileHeader")("holmes URN") shouldBe key
        metadataConfiguration.inputToPropertyMapper("tdrDataLoadHeader")("HolmesURN") shouldBe key
        metadataConfiguration.propertyToOutputMapper("expectedTDRHeader")(key) shouldBe "true"
        review shouldBe Some(ConfigUtils.DownloadFileDisplayProperty(key, 32, true))
        bagit shouldBe Some(ConfigUtils.DownloadFileDisplayProperty(key, 46, false))
      } else {
        metadataConfiguration.getPropertyType(key) shouldBe ""
        review shouldBe None
        bagit shouldBe None
      }
    }

    "give the downloadProperties config for a specified download" in {
      val metadataConfiguration = ConfigUtils.loadConfiguration
      metadataConfiguration.downloadFileDisplayProperties("MetadataDownloadTemplate").length shouldBe 26
      metadataConfiguration.downloadFileDisplayProperties("BagitExportTemplate").length shouldBe (if (witnessOverride) 44 else 42)
      metadataConfiguration.downloadFileDisplayProperties("MetadataReviewDetailTemplate").length shouldBe (if (witnessOverride) 32 else 30)
      metadataConfiguration.downloadFileDisplayProperties("UnknownClientTemplate").length shouldBe 0
    }

    "return the correct DownloadFilesOutput objects for a valid domain" in {
      val metadataConfiguration = ConfigUtils.loadConfiguration
      val outputs = metadataConfiguration.downloadFileDisplayProperties("MetadataDownloadTemplate")
      outputs.head.key shouldBe "file_path"
      outputs.head.columnIndex shouldBe 1
      outputs.head.editable shouldBe false
    }

    "return the correct DownloadFilesOutput for rights copyright" in {
      val metadataConfiguration = ConfigUtils.loadConfiguration
      val outputs = metadataConfiguration.downloadFileDisplayProperties("MetadataDownloadTemplate")
      val rightsCopyrightDownloadDisplay = outputs.find(property => property.key == "rights_copyright")
      rightsCopyrightDownloadDisplay match {
        case Some(property) =>
          property.key shouldBe "rights_copyright"
          property.columnIndex shouldBe 18
          property.editable shouldBe true
        case None => fail("Expected rights_copyright to be present in the download properties")
      }
    }

    "return no default for file_path" in {
      val metadataConfiguration = ConfigUtils.loadConfiguration
      val outputs = metadataConfiguration.downloadFileDisplayProperties("MetadataDownloadTemplate")
      val filePathProperty = outputs.find(property => property.key == "file_path")
      filePathProperty match {
        case Some(property) =>
          property.key shouldBe "file_path"
          property.editable shouldBe false
        case None => fail("Expected file_path to be present in the download properties")
      }
    }

    "return the correct DownloadFilesOutput for original identifier" in {
      val metadataConfiguration = ConfigUtils.loadConfiguration
      val outputs = metadataConfiguration.downloadFileDisplayProperties("MetadataDownloadTemplate")
      val originalIdentifierProperty = outputs.find(property => property.key == "original_identifier")
      originalIdentifierProperty match {
        case Some(property) =>
          property.key shouldBe "original_identifier"
          property.columnIndex shouldBe 26
          property.editable shouldBe true
        case None => fail("Expected original_identifier to be present in the download properties")
      }
    }

    "return unique download template column indexes" in {
      val metadataConfiguration = ConfigUtils.loadConfiguration

      List("MetadataDownloadTemplate", "MetadataReviewDetailTemplate", "BagitExportTemplate").foreach { template =>
        val outputs = metadataConfiguration.downloadFileDisplayProperties(template)
        outputs.map(_.columnIndex).distinct shouldBe outputs.map(_.columnIndex)
      }
    }

    "return an empty list for an invalid domain" in {
      val metadataConfiguration = ConfigUtils.loadConfiguration
      metadataConfiguration.downloadFileDisplayProperties("InvalidDomain") shouldBe empty
    }
  }

  "ConfigUtils should load configuration and provide a getDefaultValue method that" should {
    "return the default value for a property with a default value" in {
      val metadataConfiguration = ConfigUtils.loadConfiguration
      metadataConfiguration.getDefaultValue("rights_copyright") shouldBe "Crown"
    }

    "return an empty string for a property without a default value" in {
      val metadataConfiguration = ConfigUtils.loadConfiguration
      metadataConfiguration.getDefaultValue("file_path") shouldBe ""
    }

    "return an empty string for a non-existent property" in {
      val metadataConfiguration = ConfigUtils.loadConfiguration
      metadataConfiguration.getDefaultValue("non_existent_property") shouldBe ""
    }
  }

  "ConfigUtils should load configuration and provide a getPropertiesWithDefaultValue method that" should {
    "return a mapping of properties with a default value set" in {
      val expectedPropertiesWithDefaultValue = List("closure_type", "language", "legal_status", "description_closed", "title_closed", "rights_copyright", "held_by")
      val metadataConfiguration = ConfigUtils.loadConfiguration
      val mapping = metadataConfiguration.getPropertiesWithDefaultValue
      mapping.size shouldBe 7
      mapping.keys.toList shouldBe expectedPropertiesWithDefaultValue
      mapping("closure_type") shouldBe "Open"
      mapping("language") shouldBe "English"
      mapping("legal_status") shouldBe "Public Record(s)"
      mapping("description_closed") shouldBe "false"
      mapping("title_closed") shouldBe "false"
      mapping("rights_copyright") shouldBe "Crown"
      mapping("held_by") shouldBe "The National Archives, Kew"
    }
  }

  "AlternateKeys decoder" should {
    "preserve arbitrary string fields for extensibility" in {
      val json =
        """
          |{
          |  "tdrFileHeader": "filepath",
          |  "futureHeaderSource": "future-value",
          |  "fclExport": "Judgment-Type"
          |}
          |""".stripMargin

      val decoded = decode[AlternateKeys](json)
      decoded.isRight shouldBe true
      val alternateKeys = decoded.getOrElse(fail("Expected AlternateKeys to decode"))

      alternateKeys.values("tdrFileHeader") shouldBe "filepath"
      alternateKeys.values("futureHeaderSource") shouldBe "future-value"
      alternateKeys.values.get("fclExport") shouldBe Some("Judgment-Type")
    }

    "ignore non-string values and return None for blank fclExport" in {
      val json =
        """
          |{
          |  "tdrFileHeader": "filepath",
          |  "numericValue": 123,
          |  "booleanValue": true,
          |  "fclExport": ""
          |}
          |""".stripMargin

      val alternateKeys = decode[AlternateKeys](json).getOrElse(fail("Expected AlternateKeys to decode"))

      alternateKeys.values.contains("numericValue") shouldBe false
      alternateKeys.values.contains("booleanValue") shouldBe false
      alternateKeys.values.get("fclExport").filter(_.nonEmpty) shouldBe None
    }
  }

  "mapToMetadataEnvironmentFile" should {

    "select the witness config and schema only for the matching override" in {
      val config = "config-schema/config.json"
      val schema = "metadata-schema/baseSchema.schema.json"
      ConfigUtils.mapToMetadataEnvironmentFile(config, None) shouldBe config
      ConfigUtils.mapToMetadataEnvironmentFile(schema, None) shouldBe schema
      ConfigUtils.mapToMetadataEnvironmentFile(config, Some("TDRD-1891-")) shouldBe "config-schema/TDRD-1891-config.json"
      ConfigUtils.mapToMetadataEnvironmentFile(schema, Some("TDRD-1891-")) shouldBe "metadata-schema/TDRD-1891-baseSchema.schema.json"
    }

    "return original resource name when environment-specific file does not exist" in {
      val testCases = List(
        ("config.json", "config.json"),
        ("config-schema/config.json", "config-schema/config.json"),
        ("metadata-schema/baseSchema.schema.json", "metadata-schema/baseSchema.schema.json"),
        ("metadata/metadata-schema/baseSchema.schema.json", "metadata/metadata-schema/baseSchema.schema.json"),
        ("test.json", "test.json"),
        ("/config-schema/config.json", "/config-schema/config.json"),
        ("/metadata-schema/baseSchema.schema.json", "/metadata-schema/baseSchema.schema.json")
      )

      testCases.foreach { case (input, expected) =>
        val result = ConfigUtils.mapToMetadataEnvironmentFile(input, Some("dev-"))
        result shouldBe expected
      }
    }

    "return environment-specific file when it exists" in {
      val testCases = List(
        ("test-config/config/test.json", "test-config/config/dev-test.json"),
        ("/test-config/config/test.json", "/test-config/config/dev-test.json")
      )

      testCases.foreach { case (input, expected) =>
        val result = ConfigUtils.mapToMetadataEnvironmentFile(input, Some("dev-"))
        result shouldBe expected
      }
    }

    "return original file when environment-specific file does not exist" in {
      val resourceName = "test-config/config/test.json"
      val result = ConfigUtils.mapToMetadataEnvironmentFile(resourceName, Some("prod"))

      result shouldBe resourceName
    }
  }
}
