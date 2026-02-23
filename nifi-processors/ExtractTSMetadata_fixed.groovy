/*
 * ExtractTSMetadata - NiFi ExecuteScript Processor (Groovy)
 *
 * Extracts metadata from Transport Stream (.ts) files using ExifTool
 * and adds MISB GPS summary to flowfile attributes and ALL frame data to content.
 *
 * Requirements:
 *   - ExifTool must be installed and available in system PATH
 *   - Groovy module enabled in NiFi ExecuteScript processor
 */

import groovy.xml.XmlSlurper
import groovy.json.JsonBuilder
import org.apache.nifi.processor.io.InputStreamCallback
import org.apache.nifi.processor.io.OutputStreamCallback
import java.nio.file.Files
import java.nio.file.Path

// Get flowfile from session
def flowFile = session.get()
if (!flowFile) {
    log.debug("TS_EXTRACT: No flowfile available, returning")
    return
}

def filename = flowFile.getAttribute('filename') ?: 'unknown'
log.info("==================== TS_EXTRACT START: ${filename} ====================")

def tempFile = null
def startTime = System.currentTimeMillis()

try {
    // Create temp file for ExifTool processing
    log.debug("TS_EXTRACT: Creating temp file for ${filename}")
    tempFile = Files.createTempFile("nifi_ts_", ".ts")
    log.info("TS_EXTRACT: Temp file created: ${tempFile}")

    // Write flowfile content to temp file
    log.debug("TS_EXTRACT: Reading flowfile content into temp file")
    def readStart = System.currentTimeMillis()
    session.read(flowFile, { inputStream ->
        def bytesWritten = Files.copy(inputStream, tempFile, java.nio.file.StandardCopyOption.REPLACE_EXISTING)
        log.info("TS_EXTRACT: Wrote ${bytesWritten} bytes to temp file")
    } as InputStreamCallback)
    def readTime = System.currentTimeMillis() - readStart
    log.info("TS_EXTRACT: Flowfile read completed in ${readTime}ms")

    // Execute ExifTool to extract metadata as XML
    // -ee: Extract embedded data from ALL frames
    def exiftoolCmd = ["cmd", "/c", "C:\\Users\\mathe\\bin\\exiftool.bat", "-ee", "-X", "-c", "%-.6f", tempFile.toString()]
    log.info("TS_EXTRACT: Executing ExifTool command: ${exiftoolCmd.join(' ')}")

    def exifStart = System.currentTimeMillis()
    def process = exiftoolCmd.execute()
    log.debug("TS_EXTRACT: Process started, waiting for completion...")
    process.waitFor()
    def exifTime = System.currentTimeMillis() - exifStart

    def exitValue = process.exitValue()
    log.info("TS_EXTRACT: ExifTool completed in ${exifTime}ms with exit code: ${exitValue}")

    if (exitValue != 0) {
        def errorMsg = process.err.text
        log.error("TS_EXTRACT: ExifTool FAILED - Exit code: ${exitValue}")
        log.error("TS_EXTRACT: ExifTool stderr: ${errorMsg}")
        flowFile = session.putAttribute(flowFile, "ts.metadata.error", "ExifTool execution failed: ${errorMsg}")
        session.transfer(flowFile, REL_FAILURE)
        return
    }

    log.debug("TS_EXTRACT: Reading ExifTool output")
    def xmlOutput = process.in.text
    def xmlSize = xmlOutput.length()
    log.info("TS_EXTRACT: ExifTool output size: ${xmlSize} characters (${xmlSize / 1024} KB)")

    // Parse XML metadata
    log.debug("TS_EXTRACT: Parsing XML output")
    def parseStart = System.currentTimeMillis()
    def xml = new XmlSlurper().parseText(xmlOutput)
    xml.registerNamespace('rdf', 'http://www.w3.org/1999/02/22-rdf-syntax-ns#')
    xml.registerNamespace('MISB', 'http://ns.exiftool.org/MISB/MISB/1.0/')
    xml.registerNamespace('System', 'http://ns.exiftool.org/File/System/1.0/')
    xml.registerNamespace('File', 'http://ns.exiftool.org/File/1.0/')
    def parseTime = System.currentTimeMillis() - parseStart
    log.info("TS_EXTRACT: XML parsed in ${parseTime}ms")

    def attributes = [:]

    // Extract System metadata
    log.debug("TS_EXTRACT: Extracting system metadata")
    def description = xml.Description[0]
    def systemAttrCount = 0
    description.children().each { elem ->
        def name = elem.name()
        def nsPrefix = elem.namespaceURI() ? getNamespacePrefix(elem.namespaceURI()) : null

        if (nsPrefix && nsPrefix != 'MISB') {
            def attrKey = "${nsPrefix}.${name}"
            attributes[attrKey] = elem.text()
            systemAttrCount++
        }
    }
    log.info("TS_EXTRACT: Extracted ${systemAttrCount} system attributes")

    // Extract ALL MISB frames
    log.info("TS_EXTRACT: Starting MISB frame extraction")
    def misbFrames = []
    def currentFrame = [:]
    def frameIndex = 0
    def gpsLatMin = null, gpsLatMax = null
    def gpsLonMin = null, gpsLonMax = null
    def firstDateTime = null, lastDateTime = null
    def misbTagCount = 0

    description.children().each { elem ->
        if (elem.namespaceURI() == 'http://ns.exiftool.org/MISB/MISB/1.0/') {
            def tagName = elem.name()
            def value = elem.text()
            misbTagCount++

            // GPSDateTime marks a new MISB frame
            if (tagName == 'GPSDateTime') {
                if (currentFrame.size() > 0) {
                    currentFrame['frame_index'] = frameIndex
                    misbFrames << currentFrame
                    if (frameIndex % 100 == 0) {
                        log.debug("TS_EXTRACT: Processed frame ${frameIndex} (${currentFrame.size()} tags)")
                    }
                    frameIndex++
                }
                currentFrame = [:]
                if (!firstDateTime) firstDateTime = value
                lastDateTime = value
            }

            // Store all MISB tags for this frame (without MISB. prefix for cleaner JSON)
            currentFrame[tagName] = value
        }
    }

    // Add last MISB frame
    if (currentFrame.size() > 0) {
        currentFrame['frame_index'] = frameIndex
        misbFrames << currentFrame
        frameIndex++
    }

    log.info("TS_EXTRACT: Extracted ${misbFrames.size()} MISB frames (${misbTagCount} total MISB tags)")
    log.info("TS_EXTRACT: First timestamp: ${firstDateTime}")
    log.info("TS_EXTRACT: Last timestamp: ${lastDateTime}")

    // Calculate GPS bounds across ALL frames
    log.debug("TS_EXTRACT: Calculating GPS bounds")
    def gpsFrameCount = 0
    misbFrames.each { frame ->
        if (frame['GPSLatitude']) {
            try {
                def lat = frame['GPSLatitude'] as Double
                if (gpsLatMin == null || lat < gpsLatMin) gpsLatMin = lat
                if (gpsLatMax == null || lat > gpsLatMax) gpsLatMax = lat
                gpsFrameCount++
            } catch (Exception e) {
                log.warn("TS_EXTRACT: Invalid GPS latitude: ${frame['GPSLatitude']}")
            }
        }
        if (frame['GPSLongitude']) {
            try {
                def lon = frame['GPSLongitude'] as Double
                if (gpsLonMin == null || lon < gpsLonMin) gpsLonMin = lon
                if (gpsLonMax == null || lon > gpsLonMax) gpsLonMax = lon
            } catch (Exception e) {
                log.warn("TS_EXTRACT: Invalid GPS longitude: ${frame['GPSLongitude']}")
            }
        }
    }
    log.info("TS_EXTRACT: GPS bounds calculated from ${gpsFrameCount} frames")
    log.info("TS_EXTRACT: Lat: ${gpsLatMin} to ${gpsLatMax}, Lon: ${gpsLonMin} to ${gpsLonMax}")

    // Add MISB summary to attributes (for quick filtering/routing)
    attributes['MISB.GPSLatitudeMin'] = gpsLatMin ? String.format("%.6f", gpsLatMin) : ''
    attributes['MISB.GPSLatitudeMax'] = gpsLatMax ? String.format("%.6f", gpsLatMax) : ''
    attributes['MISB.GPSLongitudeMin'] = gpsLonMin ? String.format("%.6f", gpsLonMin) : ''
    attributes['MISB.GPSLongitudeMax'] = gpsLonMax ? String.format("%.6f", gpsLonMax) : ''
    attributes['MISB.GPSDateTimeFirst'] = firstDateTime ?: ''
    attributes['MISB.GPSDateTimeLast'] = lastDateTime ?: ''
    attributes['MISB.FrameCount'] = misbFrames.size().toString()

    // Update flowfile with extracted attributes
    log.debug("TS_EXTRACT: Adding ${attributes.size()} attributes to flowfile")
    flowFile = session.putAllAttributes(flowFile, attributes)
    log.info("TS_EXTRACT: Attributes added successfully")

    // Write ALL frame data as JSON to flowfile content
    log.debug("TS_EXTRACT: Building JSON output structure")
    def jsonOutput = [
        'file_info': [
            'filename': attributes['System.FileName'] ?: '',
            'filesize': attributes['System.FileSize'] ?: '',
            'file_type': attributes['File.FileType'] ?: '',
            'duration': attributes['M2TS.Duration'] ?: '',
            'width': attributes['H264.ImageWidth'] ?: '',
            'height': attributes['H264.ImageHeight'] ?: ''
        ],
        'summary': [
            'total_frames': misbFrames.size(),
            'gps_latitude_min': gpsLatMin,
            'gps_latitude_max': gpsLatMax,
            'gps_longitude_min': gpsLonMin,
            'gps_longitude_max': gpsLonMax,
            'gps_datetime_first': firstDateTime,
            'gps_datetime_last': lastDateTime
        ],
        'frames': misbFrames
    ]

    log.debug("TS_EXTRACT: Converting to JSON")
    def jsonStart = System.currentTimeMillis()
    def json = new JsonBuilder(jsonOutput)
    def jsonString = json.toPrettyString()
    def jsonTime = System.currentTimeMillis() - jsonStart
    log.info("TS_EXTRACT: JSON generated in ${jsonTime}ms, size: ${jsonString.length()} chars (${jsonString.length() / 1024 / 1024} MB)")

    log.debug("TS_EXTRACT: Writing JSON to flowfile content")
    def writeStart = System.currentTimeMillis()
    flowFile = session.write(flowFile, { outputStream ->
        outputStream.write(jsonString.bytes)
    } as OutputStreamCallback)
    def writeTime = System.currentTimeMillis() - writeStart
    log.info("TS_EXTRACT: JSON written to flowfile in ${writeTime}ms")

    // Add content attributes
    flowFile = session.putAttribute(flowFile, "mime.type", "application/json")
    flowFile = session.putAttribute(flowFile, "metadata.format", "misb_json")

    def totalTime = System.currentTimeMillis() - startTime
    log.info("TS_EXTRACT: SUCCESS - Extracted ${attributes.size()} attributes, ${misbFrames.size()} MISB frames")
    log.info("TS_EXTRACT: Total processing time: ${totalTime}ms (${totalTime / 1000}s)")
    log.info("TS_EXTRACT: Breakdown - Read:${readTime}ms, ExifTool:${exifTime}ms, Parse:${parseTime}ms, JSON:${jsonTime}ms, Write:${writeTime}ms")
    log.info("==================== TS_EXTRACT END: ${filename} ====================")

    session.transfer(flowFile, REL_SUCCESS)

} catch (Exception e) {
    def totalTime = System.currentTimeMillis() - startTime
    log.error("==================== TS_EXTRACT FAILED: ${filename} ====================")
    log.error("TS_EXTRACT: Exception after ${totalTime}ms: ${e.getClass().getName()}")
    log.error("TS_EXTRACT: Error message: ${e.message}")
    log.error("TS_EXTRACT: Stack trace:", e)

    flowFile = session.putAttribute(flowFile, "ts.metadata.error", e.message)
    flowFile = session.putAttribute(flowFile, "ts.metadata.trace", e.stackTrace.toString())
    session.transfer(flowFile, REL_FAILURE)

} finally {
    // Clean up temp file
    if (tempFile && Files.exists(tempFile)) {
        log.debug("TS_EXTRACT: Cleaning up temp file: ${tempFile}")
        Files.delete(tempFile)
        log.debug("TS_EXTRACT: Temp file deleted")
    }
}

// Helper function to get namespace prefix
def getNamespacePrefix(uri) {
    def nsMap = [
        'http://ns.exiftool.org/File/System/1.0/': 'System',
        'http://ns.exiftool.org/File/1.0/': 'File',
        'http://ns.exiftool.org/M2TS/M2TS/1.0/': 'M2TS',
        'http://ns.exiftool.org/H264/H264/1.0/': 'H264',
        'http://ns.exiftool.org/MISB/MISB/1.0/': 'MISB',
        'http://ns.exiftool.org/Composite/1.0/': 'Composite'
    ]
    return nsMap[uri] ?: null
}
