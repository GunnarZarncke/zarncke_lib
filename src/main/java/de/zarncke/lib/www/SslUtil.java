
package de.zarncke.lib.www;

import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.security.cert.X509Certificate;

import javax.net.ssl.HostnameVerifier;
import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManager;
import javax.net.ssl.X509TrustManager;

/**
 * This class provide various static methods that relax X509 certificate and
 * hostname verification while using the SSL over the HTTP protocol. <br/>
 * Source:
 * http://en.wikibooks.org/wiki/Programming:WebObjects/Web_Services/How_to_Trust_Any_SSL_Certificate
 * I've created an utility class that allow relaxing of the SSL trust rules. Simply add it to a package, an application
 * or a framework, and call: <code>
 * SSLUtilities.trustAllHostnames() to turn off the default hostname verification on HTTPS connection;
 * SSLUtilities.trustAllHttpsCertificates() to turn off the default certificate validation on HTTPS connection.
 * </code>
 * 
 * @author Francis Labrie
 */
public class SslUtil {

	/**
	 * Hostname verifier.
	 */
	private static HostnameVerifier _hostnameVerifier;
	/**
	 * Thrust managers.
	 */
	private static TrustManager[] _trustManagers;

	/**
	 * Set the default Hostname Verifier to an instance of a fake class that
	 * trust all hostnames.
	 */
	private static void _trustAllHostnames() {
		// Create a trust manager that does not validate certificate chains
		if (_hostnameVerifier == null) {
			_hostnameVerifier = new FakeHostnameVerifier();
		} // if
			// Install the all-trusting host name verifier:
		HttpsURLConnection.setDefaultHostnameVerifier(_hostnameVerifier);
	} // _trustAllHttpsCertificates

	/**
	 * Set the default X509 Trust Manager to an instance of a fake class that
	 * trust all certificates, even the self-signed ones.
	 */
	private static void _trustAllHttpsCertificates() {
		SSLContext context;

		// Create a trust manager that does not validate certificate chains
		if (_trustManagers == null) {
			_trustManagers = new TrustManager[] { new FakeX509TrustManager() };
		} // if
			// Install the all-trusting trust manager:
		try {
			context = SSLContext.getInstance("SSL");
			context.init(null, _trustManagers, new SecureRandom());
		} catch (GeneralSecurityException gse) {
			throw new IllegalStateException(gse.getMessage());
		} // catch
		HttpsURLConnection.setDefaultSSLSocketFactory(context.getSocketFactory());
	} // _trustAllHttpsCertificates

	/**
	 * Set the default Hostname Verifier to an instance of a fake class that
	 * trust all hostnames.
	 */
	public static void trustAllHostnames() {
		_trustAllHostnames();
	} // trustAllHostnames

	/**
	 * Set the default X509 Trust Manager to an instance of a fake class that
	 * trust all certificates, even the self-signed ones.
	 */
	public static void trustAllHttpsCertificates() {
		_trustAllHttpsCertificates();
	} // trustAllHttpsCertificates

	/**
	 * This class implements a fake hostname verificator, trusting any host
	 * name.
	 *
	 * @author Francis Labrie
	 */
	public static class FakeHostnameVerifier implements HostnameVerifier {

		/**
		 * Always return true, indicating that the host name is
		 * an acceptable match with the server's authentication scheme.
		 *
		 * @param hostname the host name.
		 * @param session the SSL session used on the connection to
		 * host.
		 * @return the true boolean value
		 * indicating the host name is trusted.
		 */
		@Override
		public boolean verify(final String hostname, final javax.net.ssl.SSLSession session) {
			return true;
		} // verify
	} // FakeHostnameVerifier

	/**
	 * This class allow any X509 certificates to be used to authenticate the
	 * remote side of a secure socket, including self-signed certificates.
	 *
	 * @author Francis Labrie
	 */
	public static class FakeX509TrustManager implements X509TrustManager {

		/**
		 * Empty array of certificate authority certificates.
		 */
		private static final X509Certificate[] _AcceptedIssuers = new X509Certificate[] {};

      /**
		 * Always trust for client SSL chain peer certificate
		 * chain with any authType authentication types.
		 *
		 * @param chain the peer certificate chain.
		 * @param authType the authentication type based on the client
		 * certificate.
		 */
		@Override
		public void checkClientTrusted(final X509Certificate[] chain, final String authType) {
		} // checkClientTrusted

		/**
		 * Always trust for server SSL chain peer certificate
		 * chain with any authType exchange algorithm types.
		 *
		 * @param chain the peer certificate chain.
		 * @param authType the key exchange algorithm used.
		 */
		@Override
		public void checkServerTrusted(final X509Certificate[] chain, final String authType) {
		} // checkServerTrusted

		/**
		 * Return an empty array of certificate authority certificates which
		 * are trusted for authenticating peers.
		 *
		 * @return a empty array of issuer certificates.
		 */
		@Override
		public X509Certificate[] getAcceptedIssuers() {
			return _AcceptedIssuers;
		} // getAcceptedIssuers
	} // FakeX509TrustManager
}