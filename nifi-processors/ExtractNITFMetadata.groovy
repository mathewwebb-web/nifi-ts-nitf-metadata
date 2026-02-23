/*
 * ExtractNITFMetadata - NiFi ExecuteScript Processor (Groovy)
 *
 * Extracts metadata from NITF (National Imagery Transmission Format) files
 * using ExifTool and adds metadata to flowfile attributes.
 *
 * Requirements:
 *   - ExifTool must be installed and available in system PATH
 *   - Groovy module enabled in NiFi ExecuteScript processor
 */

import groovy.xml.XmlSlurper
import org.apache.nifi.processor.io.InputStreamCallback
import java.nio.file.Files
import java.nio.file.Path

// Get flowfile from session
def flowFile = session.get()
if (!flowFile) {
    log.debug("NITF_EXTRACT: No flowfile available, returning")
    return
}

def filename = flowFile.getAttribute('filename') ?: 'unknown'
log.info("==================== NITF_EXTRACT START: ${filename} ====================")

def tempFile = null
def startTime = System.currentTimeMillis()

try {
    // Create temp file for ExifTool processing
    log.debug("NITF_EXTRACT: Determining file extension from filename: ${filename}")
    def ext = filename.contains('.') ? filename.substring(filename.lastIndexOf('.')) : '.nitf'
    log.info("NITF_EXTRACT: Using extension: ${ext}")

    log.debug("NITF_EXTRACT: Creating temp file")
    tempFile = Files.createTempFile("nifi_nitf_", ext)
    log.info("NITF_EXTRACT: Temp file created: ${tempFile}")

    // Write flowfile content to temp file
    log.debug("NITF_EXTRACT: Reading flowfile content into temp file")
    def readStart = System.currentTimeMillis()
    session.read(flowFile, { inputStream ->
        def bytesWritten = Files.copy(inputStream, tempFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        log.info("NITF_EXTRACT: Wrote ${bytesWritten} bytes to temp file")
    } as InputStreamCallback)
    def readTime = System.currentTimeMillis() - readStart
    log.info("NITF_EXTRACT: Flowfile read completed in ${readTime}ms")

    // Execute ExifTool with NITF-specific flags
    // -U: Extract unknown tags
    // -b: Extract binary data
    // -X: Output as XML
    // -c: GPS coordinate format
    def exiftoolCmd = ["cmd", "/c", "C:\\Users\\mathe\\bin\\exiftool.bat", "-U", "-b", "-X", "-c", "%-.6f", tempFile.toString()]
    log.info("NITF_EXTRACT: Executing ExifTool command: ${exiftoolCmd.join(' ')}")

    def exifStart = System.currentTimeMillis()
    def process = exiftoolCmd.execute()
    log.debug("NITF_EXTRACT: Process started, waiting for completion...")
    process.waitFor()
    def exifTime = System.currentTimeMillis() - exifStart

    def exitValue = process.exitValue()
    log.info("NITF_EXTRACT: ExifTool completed in ${exifTime}ms with exit code: ${exitValue}")

    if (exitValue != 0) {
        def errorMsg = process.err.text
        log.error("NITF_EXTRACT: ExifTool FAILED - Exit code: ${exitValue}")
        log.error("NITF_EXTRACT: ExifTool stderr: ${errorMsg}")
        flowFile = session.putAttribute(flowFile, "nitf.metadata.error", "ExifTool execution failed: ${errorMsg}")
        session.transfer(flowFile, REL_FAILURE)
        return
    }

    log.debug("NITF_EXTRACT: Reading ExifTool output")
    def xmlOutput = process.in.text
    def xmlSize = xmlOutput.length()
    log.info("NITF_EXTRACT: ExifTool output size: ${xmlSize} characters (${xmlSize / 1024} KB)")

    // Parse XML metadata
    log.debug("NITF_EXTRACT: Parsing XML output")
    def parseStart = System.currentTimeMillis()
    def xml = new XmlSlurper().parseText(xmlOutput)
    xml.registerNamespace('rdf', 'http://www.w3.org/1999/02/22-rdf-syntax-ns#')
    def parseTime = System.currentTimeMillis() - parseStart
    log.info("NITF_EXTRACT: XML parsed in ${parseTime}ms")

    def attributes = [:]

    // Extract all metadata from NITF file
    log.debug("NITF_EXTRACT: Extracting NITF metadata from XML")
    def description = xml.Description[0]
    def tagCount = 0
    def namespaceCount = [:]

    description.children().each { elem ->
        def name = elem.name()
        def nsPrefix = getNamespacePrefix(elem.namespaceURI())

        if (nsPrefix) {
            def attrKey = "${nsPrefix}.${name}"
            def value = elem.text()

            // Only add non-empty values
            if (value) {
                attributes[attrKey] = value
                tagCount++

                // Count tags per namespace
                namespaceCount[nsPrefix] = (namespaceCount[nsPrefix] ?: 0) + 1

                // Log some key fields
                if (name in ['FileSecurityClassification', 'OriginatorName', 'GPSLatitude', 'GPSLongitude']) {
                    log.info("NITF_EXTRACT: Found key field ${attrKey} = ${value}")
                }
            }
        }
    }

    log.info("NITF_EXTRACT: Extracted ${tagCount} NITF tags from ${namespaceCount.size()} namespaces")
    namespaceCount.each { ns, count ->
        log.debug("NITF_EXTRACT:   ${ns}: ${count} tags")
    }

    // Extract specific NITF header fields if available
    log.debug("NITF_EXTRACT: Creating convenience attributes")
    def convenienceCount = 0

    if (attributes['NITF.FileSecurityClassification']) {
        attributes['nitf.classification'] = attributes['NITF.FileSecurityClassification']
        convenienceCount++
        log.debug("NITF_EXTRACT: Added convenience attr: nitf.classification")
    }

    if (attributes['NITF.OriginatorName']) {
        attributes['nitf.originator'] = attributes['NITF.OriginatorName']
        convenienceCount++
        log.debug("NITF_EXTRACT: Added convenience attr: nitf.originator")
    }

    if (attributes['NITF.OriginatorStationID']) {
        attributes['nitf.station_id'] = attributes['NITF.OriginatorStationID']
        convenienceCount++
        log.debug("NITF_EXTRACT: Added convenience attr: nitf.station_id")
    }

    // GPS coordinates if available
    if (attributes['Composite.GPSLatitude'] && attributes['Composite.GPSLongitude']) {
        attributes['nitf.gps_latitude'] = attributes['Composite.GPSLatitude']
        attributes['nitf.gps_longitude'] = attributes['Composite.GPSLongitude']
        convenienceCount += 2
        log.info("NITF_EXTRACT: GPS coordinates found: ${attributes['Composite.GPSLatitude']}, ${attributes['Composite.GPSLongitude']}")
    } else {
        log.debug("NITF_EXTRACT: No GPS coordinates found in NITF file")
    }

    log.info("NITF_EXTRACT: Created ${convenienceCount} convenience attributes")

    // Update flowfile with extracted attributes
    log.debug("NITF_EXTRACT: Adding ${attributes.size()} attributes to flowfile")
    flowFile = session.putAllAttributes(flowFile, attributes)
    log.info("NITF_EXTRACT: Attributes added successfully")

    def totalTime = System.currentTimeMillis() - startTime
    log.info("NITF_EXTRACT: SUCCESS - Extracted ${attributes.size()} attributes")
    log.info("NITF_EXTRACT: Total processing time: ${totalTime}ms (${totalTime / 1000}s)")
    log.info("NITF_EXTRACT: Breakdown - Read:${readTime}ms, ExifTool:${exifTime}ms, Parse:${parseTime}ms")
    log.info("==================== NITF_EXTRACT END: ${filename} ====================")

    session.transfer(flowFile, REL_SUCCESS)

} catch (Exception e) {
    def totalTime = System.currentTimeMillis() - startTime
    log.error("==================== NITF_EXTRACT FAILED: ${filename} ====================")
    log.error("NITF_EXTRACT: Exception after ${totalTime}ms: ${e.getClass().getName()}")
    log.error("NITF_EXTRACT: Error message: ${e.message}")
    log.error("NITF_EXTRACT: Stack trace:", e)

    flowFile = session.putAttribute(flowFile, "nitf.metadata.error", e.message)
    flowFile = session.putAttribute(flowFile, "nitf.metadata.trace", e.stackTrace.toString())
    session.transfer(flowFile, REL_FAILURE)

} finally {
    // Clean up temp file
    if (tempFile && Files.exists(tempFile)) {
        log.debug("NITF_EXTRACT: Cleaning up temp file: ${tempFile}")
        Files.delete(tempFile)
        log.debug("NITF_EXTRACT: Temp file deleted")
    }
}

// Helper: Get namespace prefix from URI
def getNamespacePrefix(uri) {
    if (!uri) return null

    def nsMap = [
        'http://ns.exiftool.org/File/System/1.0/': 'System',
        'http://ns.exiftool.org/File/1.0/': 'File',
        'http://ns.exiftool.org/NITF/NITF/1.0/': 'NITF',
        'http://ns.exiftool.org/NITF/ImageSegment/1.0/': 'NITF.Image',
        'http://ns.exiftool.org/NITF/GraphicSegment/1.0/': 'NITF.Graphic',
        'http://ns.exiftool.org/NITF/TextSegment/1.0/': 'NITF.Text',
        'http://ns.exiftool.org/NITF/DataExtensionSegment/1.0/': 'NITF.DataExt',
        'http://ns.exiftool.org/Composite/1.0/': 'Composite',
        'http://ns.exiftool.org/XMP/XMP-dc/1.0/': 'XMP.dc',
        'http://ns.exiftool.org/EXIF/IFD0/1.0/': 'EXIF'
    ]
    return nsMap[uri] ?: null
}
