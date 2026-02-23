# TS/NITF Metadata Extraction Package

**Complete solution for extracting metadata from Transport Stream and NITF files in Apache NiFi**

Created: 2026-02-24

---

## 📦 Package Contents

```
TS-NITF-Metadata-Extraction/
│
├── nifi-processors/
│   ├── ExtractTSMetadata_fixed.groovy      # Production TS extraction script
│   └── ExtractNITFMetadata_fixed.groovy    # Production NITF extraction script
│
├── automation-scripts/
│   ├── setup_nifi_processors.py            # Create processors via REST API
│   ├── create_test_flow.py                 # Build test flow automatically
│   ├── start_processors.py                 # Start/stop processors
│   ├── test_metadata_extraction.py         # End-to-end test suite
│   └── check_flow_stats.py                 # Monitor processor statistics
│
├── test-data/
│   └── (Symlink to actual test files - see below)
│
├── documentation/
│   ├── README.md                            # Complete reference documentation
│   ├── QUICK_START.md                       # 5-minute setup guide
│   └── IMPLEMENTATION_SUMMARY.md            # Technical implementation details
│
└── README_PACKAGE.md                        # This file
```

---

## 🚀 Quick Start

**5-Minute Manual Setup (Recommended):**

1. Read: `documentation/QUICK_START.md`
2. Copy Groovy scripts to NiFi-accessible location
3. Create ExecuteScript processors in NiFi UI
4. Configure with script file paths
5. Test with sample files

**Automated Setup:**

```bash
cd automation-scripts
python setup_nifi_processors.py
python create_test_flow.py
python start_processors.py
```

---

## 📋 Prerequisites

- **Apache NiFi** 1.27.x or 2.x
- **ExifTool** (with Perl) - See documentation/README.md for installation
- **Python 3.x** (for automation scripts only)

---

## 📖 Documentation

**Start here:** `documentation/QUICK_START.md` - Get running in 5 minutes

**Complete reference:** `documentation/README.md` - Full documentation including:
- Installation instructions
- ExifTool setup
- Metadata field reference
- Usage examples
- Troubleshooting guide

**Technical details:** `documentation/IMPLEMENTATION_SUMMARY.md` - Implementation notes and testing details

---

## 🧪 Test Data

Real test files with actual MISB/NITF metadata are located at:

```
C:\Users\mathe\Desktop\HeleusDev\mft\samples\20250907-MQ2025365116-TACEX\2025_0907_114644-Z+1000\images\
```

**TS Files (with MISB metadata):**
- `niagra_falls_final_with_klv.ts` (66 MB, 5390+ MISB frames)
- `tindal_final_with_klv.ts`

**NITF Files:**
- `canberra.nitf`
- `tindal.nitf`

---

## ✨ Key Features

### Transport Stream (TS) Files
- ✅ Extracts metadata from **EVERY MISB frame** (not just the first)
- ✅ Outputs summary attributes for quick filtering
- ✅ Outputs complete JSON with all frame data
- ✅ GPS bounds calculation across all frames
- ✅ Temporal range (first/last timestamps)

### NITF Files
- ✅ Extracts all NITF headers
- ✅ Security classifications
- ✅ Image segment metadata
- ✅ GPS coordinates when available

---

## 📊 Output Format

### TS Files

**Attributes** (for routing):
```
MISB.FrameCount: 5390
MISB.GPSLatitudeMin: 43.079140
MISB.GPSLatitudeMax: 43.081252
```

**Content** (JSON with ALL frames):
```json
{
  "file_info": { "filename": "...", "duration": "0:03:35" },
  "summary": { "total_frames": 5390, "gps_latitude_min": 43.079140, ... },
  "frames": [
    { "frame_index": 0, "GPSLatitude": "43.079140", "GPSLongitude": "-79.078220", ... },
    { "frame_index": 1, ... },
    ...
  ]
}
```

### NITF Files

**Attributes**:
```
NITF.FileSecurityClassification: Unclassified
NITF.OriginatorName: MQ-4C Triton
System.FileSize: 8.2 MB
```

---

## 🔧 Production Deployment

1. **Copy scripts** to NiFi server:
   ```bash
   scp nifi-processors/*.groovy nifi-server:/opt/nifi/scripts/
   ```

2. **Configure processors** in NiFi:
   - Script Engine: Groovy
   - Script File: `/opt/nifi/scripts/ExtractTSMetadata_fixed.groovy`

3. **Integrate into flows**:
   - Add after GetFile processors
   - Route based on attributes
   - Split JSON for frame-by-frame processing

4. **Export as template** for reuse

---

## 🐛 Troubleshooting

**Common Issues:**

1. **ExifTool not found**
   - Verify: `C:\Users\[username]\bin\exiftool.bat` exists
   - Test: `perl C:\Image-ExifTool-13.51\exiftool -ver`

2. **No metadata extracted**
   - Check test files contain real metadata (not dummy data)
   - Verify ExifTool can read files manually
   - Check nifi-app.log for errors

3. **Scripts won't validate**
   - Ensure Script File path is absolute
   - Verify Script Body is empty
   - Check Groovy syntax

**Full troubleshooting guide:** See `documentation/README.md`

---

## 📞 Support Resources

- **ExifTool**: https://exiftool.org/
- **MISB Standards**: https://gwg.nga.mil/misb/
- **NITF Documentation**: https://www.gwg.nga.mil/ntb/baseline/docs/NITF_Standard/
- **NiFi Documentation**: https://nifi.apache.org/

---

## ✅ Verification

Test that everything works:

```bash
# 1. Test ExifTool
perl C:\Image-ExifTool-13.51\exiftool -ver

# 2. Test on sample file
perl C:\Image-ExifTool-13.51\exiftool -ee -X "C:\Users\mathe\Desktop\HeleusDev\mft\samples\...\niagra_falls_final_with_klv.ts" | head -100

# 3. Run automated test
cd automation-scripts
python test_metadata_extraction.py
```

---

## 🎯 Next Steps

1. ✅ Read `documentation/QUICK_START.md`
2. ✅ Set up test flow in NiFi
3. ✅ Test with sample files
4. ✅ Integrate into production flows
5. ✅ Export as NiFi template for reuse

---

**Package Version:** 1.0
**Created:** 2026-02-24
**Compatible with:** NiFi 1.27.x, 2.x
