import Foundation
import ImageIO
import Photos

enum SaveImageError: Error, Equatable {
    case invalid(String)
    case failed(String)

    var code: Int {
        switch self {
        case .invalid: return 1001
        case .failed: return 9999
        }
    }

    var message: String {
        switch self {
        case .invalid(let message), .failed(let message): return message
        }
    }
}

@MainActor protocol ImageSaver: AnyObject {
    func save(base64: String) async throws -> Int
}

@MainActor final class PhotoLibraryImageSaver: ImageSaver {
    private static let maxBase64Bytes = 24 * 1024 * 1024
    private static let maxPixels: UInt64 = 16_000_000

    private struct ImageFormat {
        let uniformTypeIdentifier: String
        let fileExtension: String
    }

    func save(base64: String) async throws -> Int {
        let image = try Self.decode(base64: base64)
        let status = await authorizationStatus()
        guard status == .authorized || status == .limited else {
            throw SaveImageError.failed("相册权限被拒绝")
        }

        try await withCheckedThrowingContinuation { (continuation: CheckedContinuation<Void, Error>) in
            PHPhotoLibrary.shared().performChanges({
                let request = PHAssetCreationRequest.forAsset()
                let options = PHAssetResourceCreationOptions()
                options.originalFilename = "\(UUID().uuidString).\(image.format.fileExtension)"
                options.uniformTypeIdentifier = image.format.uniformTypeIdentifier
                request.addResource(with: .photo, data: image.data, options: options)
            }, completionHandler: { success, error in
                if success {
                    continuation.resume()
                } else {
                    continuation.resume(throwing: SaveImageError.failed(error?.localizedDescription ?? "写入系统相册失败"))
                }
            })
        }
        return 1
    }

    private func authorizationStatus() async -> PHAuthorizationStatus {
        let status = PHPhotoLibrary.authorizationStatus(for: .addOnly)
        guard status == .notDetermined else { return status }
        return await withCheckedContinuation { continuation in
            PHPhotoLibrary.requestAuthorization(for: .addOnly) { status in
                continuation.resume(returning: status)
            }
        }
    }

    private struct DecodedImage {
        let data: Data
        let format: ImageFormat
    }

    private static func decode(base64 input: String) throws -> DecodedImage {
        let encoded = try payload(from: input)
        let normalized = String(encoded.unicodeScalars.filter { !CharacterSet.whitespacesAndNewlines.contains($0) })
        guard !normalized.isEmpty else { throw SaveImageError.invalid("Base64 图片内容不能为空") }
        guard normalized.utf8.count <= maxBase64Bytes else {
            throw SaveImageError.invalid("Base64 图片不能超过 24 MiB")
        }
        guard normalized.count % 4 != 1,
              normalized.range(of: "^[A-Za-z0-9+/]*={0,2}$", options: .regularExpression) != nil else {
            throw SaveImageError.invalid("Base64 字符串无效")
        }
        let padding = String(repeating: "=", count: (4 - normalized.count % 4) % 4)
        guard let data = Data(base64Encoded: normalized + padding, options: []) else {
            throw SaveImageError.invalid("Base64 字符串无效")
        }

        guard let source = CGImageSourceCreateWithData(data as CFData, nil),
              CGImageSourceGetCount(source) > 0,
              let identifier = CGImageSourceGetType(source) as String?,
              let format = format(for: identifier) else {
            throw SaveImageError.invalid("图片格式不支持或内容无效")
        }
        guard let properties = CGImageSourceCopyPropertiesAtIndex(source, 0, nil) as? [String: Any],
              let width = (properties[kCGImagePropertyPixelWidth as String] as? NSNumber)?.uint64Value,
              let height = (properties[kCGImagePropertyPixelHeight as String] as? NSNumber)?.uint64Value,
              width > 0, height > 0 else {
            throw SaveImageError.invalid("无法读取图片尺寸")
        }
        guard width <= maxPixels / height else {
            throw SaveImageError.invalid("图片像素不能超过 1600 万")
        }
        return DecodedImage(data: data, format: format)
    }

    private static func payload(from input: String) throws -> String {
        let trimmed = input.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { throw SaveImageError.invalid("Base64 图片内容不能为空") }
        guard trimmed.lowercased().hasPrefix("data:") else { return trimmed }
        guard let comma = trimmed.firstIndex(of: ",") else {
            throw SaveImageError.invalid("图片 Data URL 格式无效")
        }
        let metadata = trimmed[..<comma].lowercased()
        let components = metadata.split(separator: ";", omittingEmptySubsequences: false)
        guard components.first?.hasPrefix("data:image/") == true,
              components.dropFirst().contains(where: { $0 == "base64" }) else {
            throw SaveImageError.invalid("图片 Data URL 格式无效")
        }
        return String(trimmed[trimmed.index(after: comma)...])
    }

    private static func format(for identifier: String) -> ImageFormat? {
        switch identifier.lowercased() {
        case "public.png": return ImageFormat(uniformTypeIdentifier: "public.png", fileExtension: "png")
        case "public.jpeg", "public.jpg": return ImageFormat(uniformTypeIdentifier: "public.jpeg", fileExtension: "jpg")
        case "public.webp", "org.webm.webp": return ImageFormat(uniformTypeIdentifier: identifier, fileExtension: "webp")
        case "com.compuserve.gif": return ImageFormat(uniformTypeIdentifier: "com.compuserve.gif", fileExtension: "gif")
        case "com.microsoft.bmp": return ImageFormat(uniformTypeIdentifier: "com.microsoft.bmp", fileExtension: "bmp")
        default: return nil
        }
    }
}
