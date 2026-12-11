import Foundation
import ImageIO
import Photos

enum ImageSaveError: LocalizedError {
    case invalidInput, permissionDenied, writeFailed
    var errorDescription: String? {
        switch self {
        case .invalidInput: return "图片数据无效或超出大小限制"
        case .permissionDenied: return "没有保存到相册的权限"
        case .writeFailed: return "保存图片到相册失败"
        }
    }
}

@MainActor protocol ImageSaver {
    func save(base64: String, isCurrent: @escaping @MainActor () -> Bool) async throws
}

enum ImageDataDecoder {
    static let maxInputBytes = 24 * 1024 * 1024
    static let maxPixels = 16_000_000

    static func decode(_ input: String) throws -> Data {
        guard !input.isEmpty, input.utf8.count <= maxInputBytes else { throw ImageSaveError.invalidInput }
        let trimmed = input.trimmingCharacters(in: .whitespacesAndNewlines)
        let payload: Substring
        if trimmed.lowercased().hasPrefix("data:") {
            guard let comma = trimmed.firstIndex(of: ",") else { throw ImageSaveError.invalidInput }
            let header = trimmed[..<comma].lowercased()
            guard header.hasPrefix("data:image/"), header.hasSuffix(";base64") else { throw ImageSaveError.invalidInput }
            payload = trimmed[trimmed.index(after: comma)...]
        } else { payload = trimmed[...] }
        let normalized = String(payload.filter { !$0.isWhitespace })
        guard !normalized.isEmpty, let data = Data(base64Encoded: normalized),
              let source = CGImageSourceCreateWithData(data as CFData, nil),
              CGImageSourceGetCount(source) > 0,
              let properties = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [CFString: Any],
              let width = properties[kCGImagePropertyPixelWidth] as? Int,
              let height = properties[kCGImagePropertyPixelHeight] as? Int,
              width > 0, height > 0, width <= maxPixels / height,
              CGImageSourceCreateImageAtIndex(source, 0, nil) != nil else { throw ImageSaveError.invalidInput }
        return data
    }
}

@MainActor final class PhotoLibraryImageSaver: ImageSaver {
    func save(base64: String, isCurrent: @escaping @MainActor () -> Bool) async throws {
        let data = try await Task.detached(priority: .userInitiated) { try ImageDataDecoder.decode(base64) }.value
        guard isCurrent() else { throw CancellationError() }
        var status = PHPhotoLibrary.authorizationStatus(for: .addOnly)
        if status == .notDetermined {
            status = await withCheckedContinuation { continuation in
                PHPhotoLibrary.requestAuthorization(for: .addOnly) { continuation.resume(returning: $0) }
            }
        }
        guard isCurrent() else { throw CancellationError() }
        guard status == .authorized || status == .limited else { throw ImageSaveError.permissionDenied }
        try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<Void, Error>) in
            PHPhotoLibrary.shared().performChanges {
                PHAssetCreationRequest.forAsset().addResource(with: .photo, data: data, options: nil)
            } completionHandler: { success, _ in
                if success { continuation.resume() }
                else { continuation.resume(throwing: ImageSaveError.writeFailed) }
            }
        }
    }
}
