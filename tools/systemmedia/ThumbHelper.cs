using System;
using Windows.Foundation;
using Windows.Storage.Streams;

public static class ThumbHelper {
    // opObj: Windows.Foundation.IAsyncOperation<IRandomAccessStreamWithContentType> as raw object.
    // Returns byte[] on success, or a string describing the failure.
    public static object Read(object opObj) {
        try {
            var op = (IAsyncOperation<IRandomAccessStreamWithContentType>)opObj;
            while (op.Status == AsyncStatus.Started) {
                System.Threading.Thread.Sleep(20);
            }
            if (op.Status != AsyncStatus.Completed) {
                return "OP_STATUS_" + op.Status;
            }
            var stream = op.GetResults();
            if (stream == null) {
                return "STREAM_NULL";
            }
            uint size = (uint)stream.Size;
            if (size == 0) {
                return "SIZE_ZERO ctype=" + stream.ContentType;
            }
            var reader = new DataReader(stream);
            var loadOp = reader.LoadAsync(size);
            while (loadOp.Status == AsyncStatus.Started) {
                System.Threading.Thread.Sleep(20);
            }
            if (loadOp.Status != AsyncStatus.Completed) {
                return "LOAD_STATUS_" + loadOp.Status;
            }
            uint loaded = loadOp.GetResults();
            var bytes = new byte[loaded];
            reader.ReadBytes(bytes);
            return bytes;
        } catch (Exception ex) {
            return "ERROR " + ex.GetType().FullName + " :: " + ex.Message;
        }
    }
}
