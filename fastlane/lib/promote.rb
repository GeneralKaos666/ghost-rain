# frozen_string_literal: true

require "googleauth"
require "google/apis/androidpublisher_v3"
require "stringio"

# Supply can upload a bundle and edit the listing, but it has no promote
# command. Promotion is a Play API edit that copies a release between tracks.
class Promote
  VALID_TRACKS = %w[internal alpha beta production].freeze
  SCOPE = "https://www.googleapis.com/auth/androidpublisher"

  def initialize(package_name:, credentials:, from_track:, to_track:, status: "completed", tracks: VALID_TRACKS)
    @package_name = package_name
    @credentials = credentials
    @from_track = from_track
    @to_track = to_track
    @status = status
    @tracks = tracks
    validate!
  end

  def run
    service = build_service
    edit = service.insert_edit(@package_name)
    begin
      release = release_to_promote(service, edit.id)
      service.update_edit_track(
        @package_name,
        edit.id,
        @to_track,
        Google::Apis::AndroidpublisherV3::Track.new(track: @to_track, releases: [release])
      )
      service.commit_edit(@package_name, edit.id)
    rescue StandardError => e
      delete_edit(service, edit.id)
      raise e.class, "#{e.message} (promoting #{@from_track} -> #{@to_track}, version codes: #{@version_codes || 'unknown'})", e.backtrace
    end
  end

  private

  def validate!
    raise ArgumentError, "unknown track #{@from_track}" unless @tracks.include?(@from_track)
    raise ArgumentError, "unknown track #{@to_track}" unless @tracks.include?(@to_track)
    raise ArgumentError, "from and to tracks must differ" if @from_track == @to_track
    raise ArgumentError, "Play credentials are blank" if @credentials.to_s.strip.empty?
  end

  def build_service
    service = Google::Apis::AndroidpublisherV3::AndroidPublisherService.new
    service.authorization = Google::Auth::ServiceAccountCredentials.make_creds(
      json_key_io: StringIO.new(@credentials),
      scope: SCOPE
    )
    service
  end

  def release_to_promote(service, edit_id)
    track = service.get_edit_track(@package_name, edit_id, @from_track)
    releases = track.releases || []
    raise "track #{@from_track} has no releases to promote" if releases.empty?

    source = releases.max_by { |release| (release.version_codes || []).map(&:to_i).max.to_i }
    @version_codes = source.version_codes
    Google::Apis::AndroidpublisherV3::TrackRelease.new(
      name: source.name,
      version_codes: source.version_codes,
      release_notes: source.release_notes,
      status: @status
    )
  end

  def delete_edit(service, edit_id)
    service.delete_edit(@package_name, edit_id)
  rescue StandardError
    nil
  end
end
