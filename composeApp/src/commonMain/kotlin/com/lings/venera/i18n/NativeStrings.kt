@file:Suppress("ktlint:standard:max-line-length", "ktlint:standard:no-wildcard-imports")

package com.lings.venera.i18n

import androidx.compose.runtime.Composable
import com.lings.venera.generated.resources.Res
import com.lings.venera.generated.resources.a_and_b_more
import com.lings.venera.generated.resources.a_archives_b
import com.lings.venera.generated.resources.a_b
import com.lings.venera.generated.resources.a_cover
import com.lings.venera.generated.resources.a_new_version_is_available_do_you_want_to_update_now
import com.lings.venera.generated.resources.a_valid_webdav_directory_url
import com.lings.venera.generated.resources.about
import com.lings.venera.generated.resources.about_pin
import com.lings.venera.generated.resources.account
import com.lings.venera.generated.resources.accounts
import com.lings.venera.generated.resources.add
import com.lings.venera.generated.resources.add_comic_source
import com.lings.venera.generated.resources.add_keyword
import com.lings.venera.generated.resources.add_new_favorite_to
import com.lings.venera.generated.resources.add_to_default_favorite_folder
import com.lings.venera.generated.resources.add_to_favorites
import com.lings.venera.generated.resources.add_update_and_manage_comic_sources
import com.lings.venera.generated.resources.added
import com.lings.venera.generated.resources.added_c_comics_to_download_queue
import com.lings.venera.generated.resources.added_count_comics_to_download_queue
import com.lings.venera.generated.resources.added_count_comics_to_favorites
import com.lings.venera.generated.resources.added_to_download_queue
import com.lings.venera.generated.resources.added_to_favorites
import com.lings.venera.generated.resources.added_to_folder
import com.lings.venera.generated.resources.after_the_parentheses_are_the_number_of_pictures_or_the_number_of_pictures_compa_35171429
import com.lings.venera.generated.resources.aggregated
import com.lings.venera.generated.resources.aggregated_search
import com.lings.venera.generated.resources.aggregated_search_sources
import com.lings.venera.generated.resources.all
import com.lings.venera.generated.resources.all_comics
import com.lings.venera.generated.resources.all_local_favorites
import com.lings.venera.generated.resources.also_remove_files_on_disk
import com.lings.venera.generated.resources.also_save_the_first_image_of_a_chapter
import com.lings.venera.generated.resources.an_archive_file
import com.lings.venera.generated.resources.android_windows_and_macos_use_system_authentication_when_available_pin_remains_a_4ac42fd0
import com.lings.venera.generated.resources.animate_page_transitions
import com.lings.venera.generated.resources.app_aa1606
import com.lings.venera.generated.resources.app_data_import_export_data_sync_and_comic_archive_backup
import com.lings.venera.generated.resources.app_fc4a69
import com.lings.venera.generated.resources.appearance
import com.lings.venera.generated.resources.appearance_and_security
import com.lings.venera.generated.resources.append_chapter_comments_after_the_final_page
import com.lings.venera.generated.resources.application
import com.lings.venera.generated.resources.application_initialization_failed
import com.lings.venera.generated.resources.application_is_not_ready
import com.lings.venera.generated.resources.application_lock
import com.lings.venera.generated.resources.application_lock_disabled
import com.lings.venera.generated.resources.application_lock_enabled
import com.lings.venera.generated.resources.application_locked
import com.lings.venera.generated.resources.application_settings
import com.lings.venera.generated.resources.archive_files
import com.lings.venera.generated.resources.archive_selected
import com.lings.venera.generated.resources.archive_to_webdav
import com.lings.venera.generated.resources.archived_count_comics
import com.lings.venera.generated.resources.archives
import com.lings.venera.generated.resources.are_you_sure_you_want_to_clear_your_history
import com.lings.venera.generated.resources.are_you_sure_you_want_to_clear_your_read_later_list
import com.lings.venera.generated.resources.are_you_sure_you_want_to_delete_the_selected_comics
import com.lings.venera.generated.resources.are_you_sure_you_want_to_delete_this_comic
import com.lings.venera.generated.resources.artist
import com.lings.venera.generated.resources.ascending
import com.lings.venera.generated.resources.authenticate_to_continue
import com.lings.venera.generated.resources.authentication_failed
import com.lings.venera.generated.resources.authentication_failed_try_pin
import com.lings.venera.generated.resources.author_2a37f4
import com.lings.venera.generated.resources.author_5fda23
import com.lings.venera.generated.resources.authorization_required
import com.lings.venera.generated.resources.authors
import com.lings.venera.generated.resources.auto_clear_history
import com.lings.venera.generated.resources.auto_close_favorite_panel
import com.lings.venera.generated.resources.auto_close_favorite_panel_after_operation
import com.lings.venera.generated.resources.auto_favorite_cover
import com.lings.venera.generated.resources.auto_favorite_cover_when_adding_favorite
import com.lings.venera.generated.resources.auto_language_filters
import com.lings.venera.generated.resources.auto_page_turning
import com.lings.venera.generated.resources.auto_page_turning_interval
import com.lings.venera.generated.resources.auto_sync_data
import com.lings.venera.generated.resources.automatic_update_checking_enabled
import com.lings.venera.generated.resources.automatically_check_comic_source_updates
import com.lings.venera.generated.resources.available
import com.lings.venera.generated.resources.available_while_the_reader_is_open
import com.lings.venera.generated.resources.back
import com.lings.venera.generated.resources.backup_and_webdav
import com.lings.venera.generated.resources.backup_complete
import com.lings.venera.generated.resources.block
import com.lings.venera.generated.resources.blocked_comic_keywords_one_per_line
import com.lings.venera.generated.resources.blocked_comment_keywords_one_per_line
import com.lings.venera.generated.resources.blue
import com.lings.venera.generated.resources.blur_effects
import com.lings.venera.generated.resources.blur_navigation_and_elevated_surfaces_when_supported
import com.lings.venera.generated.resources.bottom_navigation_style
import com.lings.venera.generated.resources.brief
import com.lings.venera.generated.resources.browse_source_categories
import com.lings.venera.generated.resources.c_updates
import com.lings.venera.generated.resources.cache_cleared
import com.lings.venera.generated.resources.cache_limit
import com.lings.venera.generated.resources.cache_size
import com.lings.venera.generated.resources.calculate_your_favorite_from_a_comics_and_b_images
import com.lings.venera.generated.resources.cancel
import com.lings.venera.generated.resources.cancelled
import com.lings.venera.generated.resources.categories
import com.lings.venera.generated.resources.categories_page
import com.lings.venera.generated.resources.category_pages
import com.lings.venera.generated.resources.change
import com.lings.venera.generated.resources.change_folder_2de7d6
import com.lings.venera.generated.resources.change_folder_5288ad
import com.lings.venera.generated.resources.change_pin_and_enable
import com.lings.venera.generated.resources.chapter_chapter
import com.lings.venera.generated.resources.chapter_comments
import com.lings.venera.generated.resources.chapter_ep
import com.lings.venera.generated.resources.chapters
import com.lings.venera.generated.resources.check
import com.lings.venera.generated.resources.check_application_releases
import com.lings.venera.generated.resources.check_comic_source_updates
import com.lings.venera.generated.resources.check_for_updates
import com.lings.venera.generated.resources.check_for_updates_on_startup
import com.lings.venera.generated.resources.check_now_2ce5dd
import com.lings.venera.generated.resources.check_now_90a6ca
import com.lings.venera.generated.resources.check_updates
import com.lings.venera.generated.resources.check_updates_when_app_starts
import com.lings.venera.generated.resources.checked_checked_comics_and_found_updated_updates
import com.lings.venera.generated.resources.checking
import com.lings.venera.generated.resources.checking_updates
import com.lings.venera.generated.resources.chinese
import com.lings.venera.generated.resources.choose_a_folder_to_follow_updates
import com.lings.venera.generated.resources.choose_folder
import com.lings.venera.generated.resources.choose_how_the_main_destinations_are_displayed
import com.lings.venera.generated.resources.choose_how_theme_colors_are_generated
import com.lings.venera.generated.resources.choose_the_color_generation_specification
import com.lings.venera.generated.resources.clear
import com.lings.venera.generated.resources.clear_all_cached_images
import com.lings.venera.generated.resources.clear_all_logs
import com.lings.venera.generated.resources.clear_cache
import com.lings.venera.generated.resources.clear_finished
import com.lings.venera.generated.resources.clear_history
import com.lings.venera.generated.resources.clear_logs
import com.lings.venera.generated.resources.clear_pin
import com.lings.venera.generated.resources.clear_search_history
import com.lings.venera.generated.resources.clear_specific_reader_settings_for_all_comics
import com.lings.venera.generated.resources.clear_specific_reader_settings_for_this_comic
import com.lings.venera.generated.resources.clear_specific_reader_settings_for_this_device
import com.lings.venera.generated.resources.clear_unfavorited
import com.lings.venera.generated.resources.click_favorite
import com.lings.venera.generated.resources.click_favorite_item
import com.lings.venera.generated.resources.click_if_login_expired
import com.lings.venera.generated.resources.click_to_select_an_image
import com.lings.venera.generated.resources.close
import com.lings.venera.generated.resources.close_folder_selection_after_a_change
import com.lings.venera.generated.resources.cloudflare_verification_is_not_complete
import com.lings.venera.generated.resources.cloudflare_verification_required
import com.lings.venera.generated.resources.collapse
import com.lings.venera.generated.resources.collect_the_image
import com.lings.venera.generated.resources.collection_time
import com.lings.venera.generated.resources.color_specification
import com.lings.venera.generated.resources.comic
import com.lings.venera.generated.resources.comic_archive
import com.lings.venera.generated.resources.comic_archive_backup
import com.lings.venera.generated.resources.comic_display
import com.lings.venera.generated.resources.comic_information
import com.lings.venera.generated.resources.comic_source
import com.lings.venera.generated.resources.comic_source_index_url
import com.lings.venera.generated.resources.comic_source_initialization_failed_retry_from_the_comic_source_page
import com.lings.venera.generated.resources.comic_source_list
import com.lings.venera.generated.resources.comic_source_not_found
import com.lings.venera.generated.resources.comic_source_not_found_s
import com.lings.venera.generated.resources.comic_source_settings
import com.lings.venera.generated.resources.comic_title_author_or_tag
import com.lings.venera.generated.resources.comics
import com.lings.venera.generated.resources.comics_number
import com.lings.venera.generated.resources.comics_percentage
import com.lings.venera.generated.resources.comment
import com.lings.venera.generated.resources.comment_font_size
import com.lings.venera.generated.resources.comment_keyword_blocking
import com.lings.venera.generated.resources.comment_sent
import com.lings.venera.generated.resources.comments
import com.lings.venera.generated.resources.comments_count
import com.lings.venera.generated.resources.compact
import com.lings.venera.generated.resources.completed
import com.lings.venera.generated.resources.compressing
import com.lings.venera.generated.resources.confirm
import com.lings.venera.generated.resources.confirm_pin
import com.lings.venera.generated.resources.connection_successful
import com.lings.venera.generated.resources.content
import com.lings.venera.generated.resources.content_and_favorites
import com.lings.venera.generated.resources.content_settings_saved
import com.lings.venera.generated.resources.content_to_finish_later
import com.lings.venera.generated.resources.continue_reading
import com.lings.venera.generated.resources.continuous
import com.lings.venera.generated.resources.continuous_left_to_right
import com.lings.venera.generated.resources.continuous_right_to_left
import com.lings.venera.generated.resources.continuous_top_to_bottom
import com.lings.venera.generated.resources.convert_to_local
import com.lings.venera.generated.resources.cookies
import com.lings.venera.generated.resources.copied
import com.lings.venera.generated.resources.copied_count_comics
import com.lings.venera.generated.resources.copy
import com.lings.venera.generated.resources.copy_id
import com.lings.venera.generated.resources.copy_image
import com.lings.venera.generated.resources.copy_link
import com.lings.venera.generated.resources.copy_the_title_successfully
import com.lings.venera.generated.resources.copy_title
import com.lings.venera.generated.resources.copy_to_app_local_path
import com.lings.venera.generated.resources.copy_to_folder
import com.lings.venera.generated.resources.copy_url
import com.lings.venera.generated.resources.could_not_load_network_favorite_folders
import com.lings.venera.generated.resources.could_not_start_download
import com.lings.venera.generated.resources.count_chapters
import com.lings.venera.generated.resources.count_comics
import com.lings.venera.generated.resources.count_errors
import com.lings.venera.generated.resources.count_favorite_images
import com.lings.venera.generated.resources.count_likes
import com.lings.venera.generated.resources.count_pages
import com.lings.venera.generated.resources.cover
import com.lings.venera.generated.resources.create
import com.lings.venera.generated.resources.create_a_folder
import com.lings.venera.generated.resources.create_a_folder_and_add_comics_before_following_updates
import com.lings.venera.generated.resources.create_a_folder_and_add_comics_from_the_comic_details_page
import com.lings.venera.generated.resources.create_account
import com.lings.venera.generated.resources.create_folder
import com.lings.venera.generated.resources.create_rename_delete_and_set_the_default_folder
import com.lings.venera.generated.resources.created_successfully
import com.lings.venera.generated.resources.current_version_is_version
import com.lings.venera.generated.resources.custom
import com.lings.venera.generated.resources.custom_image_processing
import com.lings.venera.generated.resources.dark
import com.lings.venera.generated.resources.data
import com.lings.venera.generated.resources.data_and_diagnostics
import com.lings.venera.generated.resources.data_sync
import com.lings.venera.generated.resources.date
import com.lings.venera.generated.resources.date_desc
import com.lings.venera.generated.resources.debug
import com.lings.venera.generated.resources.default
import com.lings.venera.generated.resources.default_search_target
import com.lings.venera.generated.resources.delete
import com.lings.venera.generated.resources.delete_a_images
import com.lings.venera.generated.resources.delete_all_unavailable_local_favorite_items_584576
import com.lings.venera.generated.resources.delete_all_unavailable_local_favorite_items_ea78e5
import com.lings.venera.generated.resources.delete_c_comics
import com.lings.venera.generated.resources.delete_chapters
import com.lings.venera.generated.resources.delete_comic
import com.lings.venera.generated.resources.delete_comic_source_n
import com.lings.venera.generated.resources.delete_count_selected_archives
import com.lings.venera.generated.resources.delete_count_selected_chapters
import com.lings.venera.generated.resources.delete_count_selected_images
import com.lings.venera.generated.resources.delete_count_selected_items
import com.lings.venera.generated.resources.delete_folder_28807e
import com.lings.venera.generated.resources.delete_folder_e556e7
import com.lings.venera.generated.resources.delete_folder_f
import com.lings.venera.generated.resources.delete_selected
import com.lings.venera.generated.resources.delete_selected_archive_files
import com.lings.venera.generated.resources.delete_this_favorite_image
import com.lings.venera.generated.resources.delete_unavailable_favorites
import com.lings.venera.generated.resources.deleted_a_failed_b
import com.lings.venera.generated.resources.deleted_a_favorite_items_2b3086
import com.lings.venera.generated.resources.deleted_a_favorite_items_6d655a
import com.lings.venera.generated.resources.deleted_count_comics
import com.lings.venera.generated.resources.deleting
import com.lings.venera.generated.resources.descending
import com.lings.venera.generated.resources.description
import com.lings.venera.generated.resources.deselect
import com.lings.venera.generated.resources.deselect_all
import com.lings.venera.generated.resources.detailed
import com.lings.venera.generated.resources.details
import com.lings.venera.generated.resources.device
import com.lings.venera.generated.resources.disable
import com.lings.venera.generated.resources.disable_application_lock
import com.lings.venera.generated.resources.disable_application_lock_and_remove_pin
import com.lings.venera.generated.resources.disable_application_lock_and_remove_the_saved_pin
import com.lings.venera.generated.resources.disable_length_limitation
import com.lings.venera.generated.resources.disabled
import com.lings.venera.generated.resources.disabled_set_a_pin_to_enable
import com.lings.venera.generated.resources.display
import com.lings.venera.generated.resources.display_mode_of_comic_list
import com.lings.venera.generated.resources.display_mode_of_comic_tile
import com.lings.venera.generated.resources.display_time_battery_info_in_reader
import com.lings.venera.generated.resources.dns_overrides
import com.lings.venera.generated.resources.dns_overrides_one_host_address_per_line
import com.lings.venera.generated.resources.do_not_report_any_issues_related_to_sources_to_app_repo
import com.lings.venera.generated.resources.do_you_want_to_mark_all_as_read
import com.lings.venera.generated.resources.done
import com.lings.venera.generated.resources.double_tap
import com.lings.venera.generated.resources.double_tap_to_zoom
import com.lings.venera.generated.resources.down
import com.lings.venera.generated.resources.download
import com.lings.venera.generated.resources.download_all
import com.lings.venera.generated.resources.download_all_chapters
import com.lings.venera.generated.resources.download_and_import
import com.lings.venera.generated.resources.download_complete
import com.lings.venera.generated.resources.download_data
import com.lings.venera.generated.resources.download_selected
import com.lings.venera.generated.resources.download_speed
import com.lings.venera.generated.resources.download_started
import com.lings.venera.generated.resources.download_threads
import com.lings.venera.generated.resources.downloading
import com.lings.venera.generated.resources.downloading_data
import com.lings.venera.generated.resources.downloads_and_cache
import com.lings.venera.generated.resources.downvote
import com.lings.venera.generated.resources.dynamic_color
import com.lings.venera.generated.resources.earlier
import com.lings.venera.generated.resources.edit
import com.lings.venera.generated.resources.ehviewer_default
import com.lings.venera.generated.resources.ehviewer_downloads
import com.lings.venera.generated.resources.enable
import com.lings.venera.generated.resources.enable_comic_specific_settings
import com.lings.venera.generated.resources.enable_device_specific_settings
import com.lings.venera.generated.resources.enable_dns_overrides
import com.lings.venera.generated.resources.enabled_with_system_authentication_and_pin_fallback
import com.lings.venera.generated.resources.end
import com.lings.venera.generated.resources.end_time
import com.lings.venera.generated.resources.english
import com.lings.venera.generated.resources.enter_pin
import com.lings.venera.generated.resources.entire_comic
import com.lings.venera.generated.resources.error
import com.lings.venera.generated.resources.errors
import com.lings.venera.generated.resources.exit
import com.lings.venera.generated.resources.exit_multi_select
import com.lings.venera.generated.resources.explore
import com.lings.venera.generated.resources.explore_page
import com.lings.venera.generated.resources.explore_pages
import com.lings.venera.generated.resources.explore_pages_categories_and_rankings_appear_here_after_a_source_is_installed
import com.lings.venera.generated.resources.explore_search_and_local_favorites
import com.lings.venera.generated.resources.export
import com.lings.venera.generated.resources.export_app_data
import com.lings.venera.generated.resources.export_as_cbz
import com.lings.venera.generated.resources.export_as_epub
import com.lings.venera.generated.resources.export_as_pdf
import com.lings.venera.generated.resources.export_cancelled
import com.lings.venera.generated.resources.export_logs
import com.lings.venera.generated.resources.export_or_import_settings_accounts_sources_favorites_history_and_databases
import com.lings.venera.generated.resources.exported
import com.lings.venera.generated.resources.exported_to_path
import com.lings.venera.generated.resources.exporting
import com.lings.venera.generated.resources.expressive
import com.lings.venera.generated.resources.failed
import com.lings.venera.generated.resources.failed_a
import com.lings.venera.generated.resources.failed_failed
import com.lings.venera.generated.resources.failed_to_import
import com.lings.venera.generated.resources.failed_to_initialize_application
import com.lings.venera.generated.resources.failed_to_load
import com.lings.venera.generated.resources.failed_to_load_chapter
import com.lings.venera.generated.resources.failed_to_load_comments
import com.lings.venera.generated.resources.failed_to_load_details
import com.lings.venera.generated.resources.failed_to_load_network_favorites
import com.lings.venera.generated.resources.failed_to_load_ranking
import com.lings.venera.generated.resources.failed_to_set_pin
import com.lings.venera.generated.resources.favorite
import com.lings.venera.generated.resources.favorite_individual_pages
import com.lings.venera.generated.resources.favorite_num
import com.lings.venera.generated.resources.favorite_num_compare_comic_pages
import com.lings.venera.generated.resources.favorited
import com.lings.venera.generated.resources.favorited_in_count_folders
import com.lings.venera.generated.resources.favorites
import com.lings.venera.generated.resources.favorites_page
import com.lings.venera.generated.resources.favoritescomparecomicpages
import com.lings.venera.generated.resources.fidelity
import com.lings.venera.generated.resources.filter
import com.lings.venera.generated.resources.filter_reading_status
import com.lings.venera.generated.resources.filters
import com.lings.venera.generated.resources.finished
import com.lings.venera.generated.resources.floating
import com.lings.venera.generated.resources.folder
import com.lings.venera.generated.resources.folder_already_exists
import com.lings.venera.generated.resources.folder_created
import com.lings.venera.generated.resources.folder_is_not_linked
import com.lings.venera.generated.resources.folder_name
import com.lings.venera.generated.resources.folder_renamed
import com.lings.venera.generated.resources.folders
import com.lings.venera.generated.resources.follow_updates
import com.lings.venera.generated.resources.fruit_salad
import com.lings.venera.generated.resources.full_screen
import com.lings.venera.generated.resources.full_screen_is_not_available
import com.lings.venera.generated.resources.fullscreen
import com.lings.venera.generated.resources.gallery_left_to_right
import com.lings.venera.generated.resources.gallery_right_to_left
import com.lings.venera.generated.resources.gallery_top_to_bottom
import com.lings.venera.generated.resources.gallery_view
import com.lings.venera.generated.resources.go
import com.lings.venera.generated.resources.green
import com.lings.venera.generated.resources.group_group
import com.lings.venera.generated.resources.help_92005e
import com.lings.venera.generated.resources.help_c47ae1
import com.lings.venera.generated.resources.higher_values_use_more_memory
import com.lings.venera.generated.resources.history
import com.lings.venera.generated.resources.home
import com.lings.venera.generated.resources.home_page
import com.lings.venera.generated.resources.if_you_import_an_ehviewer_s_database_program_will_automatically_create_folders_a_f7d6540c
import com.lings.venera.generated.resources.ignore_certificate_errors
import com.lings.venera.generated.resources.ignore_invalid_certificates
import com.lings.venera.generated.resources.image_favorites
import com.lings.venera.generated.resources.image_favorites_greater_than
import com.lings.venera.generated.resources.image_favorites_statistics_type
import com.lings.venera.generated.resources.import
import com.lings.venera.generated.resources.import_app_data
import com.lings.venera.generated.resources.import_cbz_zip_7z_or_cb7_files_or_download_chapters_from_comic_details
import com.lings.venera.generated.resources.import_comics
import com.lings.venera.generated.resources.import_failed
import com.lings.venera.generated.resources.import_from_file
import com.lings.venera.generated.resources.import_method
import com.lings.venera.generated.resources.import_migrated_comics
import com.lings.venera.generated.resources.import_previous_version_data
import com.lings.venera.generated.resources.import_result
import com.lings.venera.generated.resources.import_settings_sources_favorites_history_downloads_and_local_comics_from_the_pr_90b1047f
import com.lings.venera.generated.resources.import_to_local
import com.lings.venera.generated.resources.imported
import com.lings.venera.generated.resources.imported_a_comics
import com.lings.venera.generated.resources.imported_a_comics_loaded_b_pages_received_c_comics
import com.lings.venera.generated.resources.imported_count_comics
import com.lings.venera.generated.resources.imported_count_comics_into_folder
import com.lings.venera.generated.resources.imported_count_items_failed_stores
import com.lings.venera.generated.resources.imported_count_items_from_previous_version
import com.lings.venera.generated.resources.imported_favorites
import com.lings.venera.generated.resources.imported_favorites_favorites_histories_histories_and_images_image_favorites
import com.lings.venera.generated.resources.imported_imported_and_skipped_skipped
import com.lings.venera.generated.resources.importing
import com.lings.venera.generated.resources.incorrect_pin
import com.lings.venera.generated.resources.info
import com.lings.venera.generated.resources.information
import com.lings.venera.generated.resources.initial_page
import com.lings.venera.generated.resources.input_does_not_match_the_required_format
import com.lings.venera.generated.resources.install
import com.lings.venera.generated.resources.install_a_comic_source_then_start_from_explore_or_search
import com.lings.venera.generated.resources.install_and_enable_a_source_that_supports_search_first
import com.lings.venera.generated.resources.install_and_manage
import com.lings.venera.generated.resources.install_from_a_url_or_a_javascript_config_file
import com.lings.venera.generated.resources.install_one_from_the_source_list_below
import com.lings.venera.generated.resources.installed
import com.lings.venera.generated.resources.installed_name
import com.lings.venera.generated.resources.installing
import com.lings.venera.generated.resources.interaction
import com.lings.venera.generated.resources.invalid_cookies
import com.lings.venera.generated.resources.invalid_favorite_folder_file
import com.lings.venera.generated.resources.invert_selection
import com.lings.venera.generated.resources.japanese
import com.lings.venera.generated.resources.javascript
import com.lings.venera.generated.resources.js_evaluator
import com.lings.venera.generated.resources.jump
import com.lings.venera.generated.resources.jump_to_detail
import com.lings.venera.generated.resources.jump_to_page
import com.lings.venera.generated.resources.keep_an_independent_copy_in_the_configured_local_library
import com.lings.venera.generated.resources.keep_for_days_days
import com.lings.venera.generated.resources.keep_reader_settings_independent_on_this_device
import com.lings.venera.generated.resources.keep_the_platform_status_bar_visible
import com.lings.venera.generated.resources.keyword
import com.lings.venera.generated.resources.keyword_blocking
import com.lings.venera.generated.resources.language
import com.lings.venera.generated.resources.language_initial_page_and_automatic_history_cleanup
import com.lings.venera.generated.resources.last_half_year
import com.lings.venera.generated.resources.last_month
import com.lings.venera.generated.resources.last_reading
import com.lings.venera.generated.resources.last_sync_failed
import com.lings.venera.generated.resources.last_sync_time
import com.lings.venera.generated.resources.last_synced
import com.lings.venera.generated.resources.last_week
import com.lings.venera.generated.resources.last_year
import com.lings.venera.generated.resources.latest
import com.lings.venera.generated.resources.layout
import com.lings.venera.generated.resources.light
import com.lings.venera.generated.resources.like
import com.lings.venera.generated.resources.likes
import com.lings.venera.generated.resources.limit_image_width
import com.lings.venera.generated.resources.linked
import com.lings.venera.generated.resources.load_more
import com.lings.venera.generated.resources.load_next_page
import com.lings.venera.generated.resources.loading
import com.lings.venera.generated.resources.loading_chapter
import com.lings.venera.generated.resources.loading_comic_source_list
import com.lings.venera.generated.resources.loading_comic_sources
import com.lings.venera.generated.resources.loading_network_favorites
import com.lings.venera.generated.resources.local
import com.lings.venera.generated.resources.local_comic_collection_is_not_supported_at_present
import com.lings.venera.generated.resources.local_comics
import com.lings.venera.generated.resources.local_favorites
import com.lings.venera.generated.resources.local_library_updated_moved_moved_missing_missing
import com.lings.venera.generated.resources.local_path_not_found
import com.lings.venera.generated.resources.log
import com.lings.venera.generated.resources.log_in
import com.lings.venera.generated.resources.log_out
import com.lings.venera.generated.resources.log_out_from_this_comic_source_account
import com.lings.venera.generated.resources.logged_in
import com.lings.venera.generated.resources.logged_out
import com.lings.venera.generated.resources.logging_in
import com.lings.venera.generated.resources.login
import com.lings.venera.generated.resources.login_is_not_supported
import com.lings.venera.generated.resources.login_with_webview
import com.lings.venera.generated.resources.logs
import com.lings.venera.generated.resources.long_press_and_drag_to_reorder
import com.lings.venera.generated.resources.long_press_on_the_favorite_button_to_quickly_add_to_this_folder
import com.lings.venera.generated.resources.long_press_to_zoom
import com.lings.venera.generated.resources.long_press_zoom_position
import com.lings.venera.generated.resources.maintenance
import com.lings.venera.generated.resources.manage
import com.lings.venera.generated.resources.manage_comic_sources
import com.lings.venera.generated.resources.manage_favorite_folders
import com.lings.venera.generated.resources.manage_folders
import com.lings.venera.generated.resources.mark_all_as_read
import com.lings.venera.generated.resources.migrate
import com.lings.venera.generated.resources.migrate_all
import com.lings.venera.generated.resources.migrate_comics
import com.lings.venera.generated.resources.migrate_selected
import com.lings.venera.generated.resources.migrating_legacy_data
import com.lings.venera.generated.resources.migration_completed
import com.lings.venera.generated.resources.migration_failed
import com.lings.venera.generated.resources.migration_file_saved_path
import com.lings.venera.generated.resources.minappversion_version_is_required
import com.lings.venera.generated.resources.monochrome
import com.lings.venera.generated.resources.more_4bab2d
import com.lings.venera.generated.resources.more_content
import com.lings.venera.generated.resources.more_e7c95b
import com.lings.venera.generated.resources.mouse_scroll_speed
import com.lings.venera.generated.resources.move
import com.lings.venera.generated.resources.move_favorite_after_read
import com.lings.venera.generated.resources.move_favorite_after_reading
import com.lings.venera.generated.resources.move_to_first
import com.lings.venera.generated.resources.move_to_folder
import com.lings.venera.generated.resources.moved_count_comics
import com.lings.venera.generated.resources.moving_local_comics
import com.lings.venera.generated.resources.multi_select
import com.lings.venera.generated.resources.multiple_archive_files
import com.lings.venera.generated.resources.multiple_comics
import com.lings.venera.generated.resources.name_6ae999
import com.lings.venera.generated.resources.name_709a23
import com.lings.venera.generated.resources.name_asc
import com.lings.venera.generated.resources.name_desc
import com.lings.venera.generated.resources.navigation
import com.lings.venera.generated.resources.network
import com.lings.venera.generated.resources.network_and_storage
import com.lings.venera.generated.resources.network_favorite_pages
import com.lings.venera.generated.resources.network_favorites
import com.lings.venera.generated.resources.network_favorites_updated
import com.lings.venera.generated.resources.network_settings_saved
import com.lings.venera.generated.resources.neutral
import com.lings.venera.generated.resources.new_favorite_position
import com.lings.venera.generated.resources.new_folder
import com.lings.venera.generated.resources.new_folder_name
import com.lings.venera.generated.resources.new_name
import com.lings.venera.generated.resources.new_pin
import com.lings.venera.generated.resources.new_version
import com.lings.venera.generated.resources.new_version_available
import com.lings.venera.generated.resources.new_version_available_version
import com.lings.venera.generated.resources.next
import com.lings.venera.generated.resources.next_chapter
import com.lings.venera.generated.resources.next_page
import com.lings.venera.generated.resources.no_archive_files
import com.lings.venera.generated.resources.no_category_content
import com.lings.venera.generated.resources.no_category_pages
import com.lings.venera.generated.resources.no_comic_sources
import com.lings.venera.generated.resources.no_comics_in_this_folder
import com.lings.venera.generated.resources.no_comics_to_migrate
import com.lings.venera.generated.resources.no_comments_yet
import com.lings.venera.generated.resources.no_content
import com.lings.venera.generated.resources.no_download_tasks
import com.lings.venera.generated.resources.no_enabled_comic_sources
import com.lings.venera.generated.resources.no_explore_pages
import com.lings.venera.generated.resources.no_favorite_folders
import com.lings.venera.generated.resources.no_folders_available
import com.lings.venera.generated.resources.no_image_favorites
import com.lings.venera.generated.resources.no_items
import com.lings.venera.generated.resources.no_local_comics
import com.lings.venera.generated.resources.no_local_favorite_folders
import com.lings.venera.generated.resources.no_logs
import com.lings.venera.generated.resources.no_network_favorites
import com.lings.venera.generated.resources.no_new_updates
import com.lings.venera.generated.resources.no_new_version_available
import com.lings.venera.generated.resources.no_previous_version_data_was_found
import com.lings.venera.generated.resources.no_ranking_content
import com.lings.venera.generated.resources.no_result
import com.lings.venera.generated.resources.no_results
import com.lings.venera.generated.resources.no_results_found
import com.lings.venera.generated.resources.no_search_results_found
import com.lings.venera.generated.resources.no_searchable_comic_sources
import com.lings.venera.generated.resources.no_updates
import com.lings.venera.generated.resources.no_updates_found
import com.lings.venera.generated.resources.no_valid_comics_found
import com.lings.venera.generated.resources.none
import com.lings.venera.generated.resources.not_added
import com.lings.venera.generated.resources.not_configured
import com.lings.venera.generated.resources.not_enable
import com.lings.venera.generated.resources.not_favorited
import com.lings.venera.generated.resources.not_synced_yet
import com.lings.venera.generated.resources.number_of_images_preloaded
import com.lings.venera.generated.resources.off
import com.lings.venera.generated.resources.offline_tasks
import com.lings.venera.generated.resources.ok
import com.lings.venera.generated.resources.on
import com.lings.venera.generated.resources.on_the_image_browsing_page_you_can_quickly_collect_images_by_sliding_horizontall_6e9203e3
import com.lings.venera.generated.resources.once_the_operation_is_successful_app_will_automatically_sync_data_with_the_server
import com.lings.venera.generated.resources.only_applies_when_multiple_images_are_shown
import com.lings.venera.generated.resources.only_valid_for_this_run
import com.lings.venera.generated.resources.open
import com.lings.venera.generated.resources.open_comic
import com.lings.venera.generated.resources.open_folder
import com.lings.venera.generated.resources.open_folder_is_not_supported_on_this_platform
import com.lings.venera.generated.resources.open_help
import com.lings.venera.generated.resources.open_in_browser
import com.lings.venera.generated.resources.open_link
import com.lings.venera.generated.resources.open_log
import com.lings.venera.generated.resources.open_release_page
import com.lings.venera.generated.resources.open_source_licenses
import com.lings.venera.generated.resources.open_the_issue_tracker
import com.lings.venera.generated.resources.opening_the_database
import com.lings.venera.generated.resources.operation
import com.lings.venera.generated.resources.operation_failed
import com.lings.venera.generated.resources.orange
import com.lings.venera.generated.resources.order
import com.lings.venera.generated.resources.page
import com.lings.venera.generated.resources.page_1_count
import com.lings.venera.generated.resources.page_a
import com.lings.venera.generated.resources.page_animation
import com.lings.venera.generated.resources.page_page
import com.lings.venera.generated.resources.page_visibility
import com.lings.venera.generated.resources.pages
import com.lings.venera.generated.resources.paging
import com.lings.venera.generated.resources.palette_style
import com.lings.venera.generated.resources.password
import com.lings.venera.generated.resources.path_copied_to_clipboard
import com.lings.venera.generated.resources.pause
import com.lings.venera.generated.resources.pause_all
import com.lings.venera.generated.resources.paused
import com.lings.venera.generated.resources.photo_view
import com.lings.venera.generated.resources.pin
import com.lings.venera.generated.resources.pin_cleared
import com.lings.venera.generated.resources.pin_is_stored_locally_and_cannot_be_recovered_if_forgotten_app_data_must_be_cleared
import com.lings.venera.generated.resources.pin_set
import com.lings.venera.generated.resources.pink
import com.lings.venera.generated.resources.pins_do_not_match
import com.lings.venera.generated.resources.place_local_folders_before_network_favorites
import com.lings.venera.generated.resources.please_add_some_sources
import com.lings.venera.generated.resources.please_check_your_settings
import com.lings.venera.generated.resources.preparing_application_data
import com.lings.venera.generated.resources.preparing_browser
import com.lings.venera.generated.resources.press_position
import com.lings.venera.generated.resources.preview
import com.lings.venera.generated.resources.previous
import com.lings.venera.generated.resources.previous_chapter
import com.lings.venera.generated.resources.previous_page
import com.lings.venera.generated.resources.previous_version_data
import com.lings.venera.generated.resources.project
import com.lings.venera.generated.resources.proxy
import com.lings.venera.generated.resources.proxy_dns_downloads_cache_and_local_comic_storage
import com.lings.venera.generated.resources.proxy_system_direct_host_port
import com.lings.venera.generated.resources.pull_down_to_refresh
import com.lings.venera.generated.resources.purple
import com.lings.venera.generated.resources.queued
import com.lings.venera.generated.resources.quick_collect_image
import com.lings.venera.generated.resources.quick_favorite
import com.lings.venera.generated.resources.rainbow
import com.lings.venera.generated.resources.ranking
import com.lings.venera.generated.resources.rate_rating
import com.lings.venera.generated.resources.rating
import com.lings.venera.generated.resources.rating_rating
import com.lings.venera.generated.resources.re_enter_pin
import com.lings.venera.generated.resources.re_login
import com.lings.venera.generated.resources.read
import com.lings.venera.generated.resources.read_later
import com.lings.venera.generated.resources.reader
import com.lings.venera.generated.resources.reader_actions
import com.lings.venera.generated.resources.reader_settings
import com.lings.venera.generated.resources.reading
import com.lings.venera.generated.resources.reading_history
import com.lings.venera.generated.resources.reading_mode
import com.lings.venera.generated.resources.reading_modes_page_turning_and_reader_display
import com.lings.venera.generated.resources.recommendations
import com.lings.venera.generated.resources.red
import com.lings.venera.generated.resources.refresh
import com.lings.venera.generated.resources.refresh_all_histories
import com.lings.venera.generated.resources.refresh_completed_success_success_failed_failed_skipped_skipped
import com.lings.venera.generated.resources.refresh_failed
import com.lings.venera.generated.resources.refresh_info
import com.lings.venera.generated.resources.refresh_success
import com.lings.venera.generated.resources.refresh_the_comic_source_index_after_startup
import com.lings.venera.generated.resources.refreshed_successfully
import com.lings.venera.generated.resources.refreshing
import com.lings.venera.generated.resources.refreshing_histories
import com.lings.venera.generated.resources.related
import com.lings.venera.generated.resources.release_history
import com.lings.venera.generated.resources.release_to_refresh
import com.lings.venera.generated.resources.reload
import com.lings.venera.generated.resources.reload_all_installed_comic_sources
import com.lings.venera.generated.resources.reload_configs
import com.lings.venera.generated.resources.reload_sources_and_evaluate_javascript
import com.lings.venera.generated.resources.reloaded
import com.lings.venera.generated.resources.remote_path
import com.lings.venera.generated.resources.remove
import com.lings.venera.generated.resources.remove_all_finished_download_records
import com.lings.venera.generated.resources.remove_c_comics_from_all_favorite_folders
import com.lings.venera.generated.resources.remove_comic_from_favorite
import com.lings.venera.generated.resources.remove_from_read_later
import com.lings.venera.generated.resources.remove_local_favorite_and_history
import com.lings.venera.generated.resources.remove_record
import com.lings.venera.generated.resources.remove_record_only
import com.lings.venera.generated.resources.remove_this_comic_from_all_favorite_folders
import com.lings.venera.generated.resources.remove_this_download_record
import com.lings.venera.generated.resources.removed
import com.lings.venera.generated.resources.removed_from_folder
import com.lings.venera.generated.resources.rename
import com.lings.venera.generated.resources.reorder
import com.lings.venera.generated.resources.replies
import com.lings.venera.generated.resources.reply
import com.lings.venera.generated.resources.reply_to_user
import com.lings.venera.generated.resources.repo_url
import com.lings.venera.generated.resources.report_an_issue
import com.lings.venera.generated.resources.reset
import com.lings.venera.generated.resources.restart_required
import com.lings.venera.generated.resources.restart_the_app_to_apply_imported_storage_and_security_settings
import com.lings.venera.generated.resources.restart_the_app_to_finish_browser_installation
import com.lings.venera.generated.resources.restore
import com.lings.venera.generated.resources.restore_local_downloads
import com.lings.venera.generated.resources.restored_count_local_comics
import com.lings.venera.generated.resources.restoring
import com.lings.venera.generated.resources.result
import com.lings.venera.generated.resources.resume_all
import com.lings.venera.generated.resources.retry
import com.lings.venera.generated.resources.reverse
import com.lings.venera.generated.resources.reverse_chapters_in_details_and_reader
import com.lings.venera.generated.resources.reverse_default_chapter_order
import com.lings.venera.generated.resources.reverse_tap_to_turn_pages
import com.lings.venera.generated.resources.reversed_successfully
import com.lings.venera.generated.resources.run
import com.lings.venera.generated.resources.run_the_javascript_image_processor_after_downloading
import com.lings.venera.generated.resources.running
import com.lings.venera.generated.resources.save
import com.lings.venera.generated.resources.save_content_settings
import com.lings.venera.generated.resources.save_image
import com.lings.venera.generated.resources.save_network_settings
import com.lings.venera.generated.resources.saved
import com.lings.venera.generated.resources.saved_failed
import com.lings.venera.generated.resources.saved_to_path
import com.lings.venera.generated.resources.scan
import com.lings.venera.generated.resources.scan_the_current_local_path_and_restore_the_local_database
import com.lings.venera.generated.resources.scan_this_device_for_data_left_by_the_previous_venera_installation
import com.lings.venera.generated.resources.scanning_local_comic_directory
import com.lings.venera.generated.resources.score_score
import com.lings.venera.generated.resources.screen_center
import com.lings.venera.generated.resources.screen_rotation
import com.lings.venera.generated.resources.screen_rotation_is_not_available
import com.lings.venera.generated.resources.search
import com.lings.venera.generated.resources.search_all_comic_sources
import com.lings.venera.generated.resources.search_all_sources_or_one_source
import com.lings.venera.generated.resources.search_enabled_sources_that_support_search
import com.lings.venera.generated.resources.search_failed
import com.lings.venera.generated.resources.search_history
import com.lings.venera.generated.resources.search_in
import com.lings.venera.generated.resources.search_local_comics
import com.lings.venera.generated.resources.search_logs
import com.lings.venera.generated.resources.search_sources
import com.lings.venera.generated.resources.searching_count_comic_sources
import com.lings.venera.generated.resources.see_source_code_for_available_fields
import com.lings.venera.generated.resources.select
import com.lings.venera.generated.resources.select_a_directory_which_contains_multiple_archive_files
import com.lings.venera.generated.resources.select_a_directory_which_contains_the_comic_directories
import com.lings.venera.generated.resources.select_a_directory_which_contains_the_comic_files
import com.lings.venera.generated.resources.select_a_folder
import com.lings.venera.generated.resources.select_a_folder_automatic_checks_run_at_most_once_per_day_manual_checks_are_alwa_ebdaed5c
import com.lings.venera.generated.resources.select_a_folder_to_follow_updates_first
import com.lings.venera.generated.resources.select_a_venera_comics_file_to_import
import com.lings.venera.generated.resources.select_all
import com.lings.venera.generated.resources.select_an_archive_file_cbz_zip_7z_cb7
import com.lings.venera.generated.resources.select_an_ehviewer_database_and_a_download_folder
import com.lings.venera.generated.resources.select_an_image_on_screen
import com.lings.venera.generated.resources.select_chapters
import com.lings.venera.generated.resources.select_chapters_from_comic_details_to_download_them
import com.lings.venera.generated.resources.select_file_5c0c87
import com.lings.venera.generated.resources.select_file_63f72d
import com.lings.venera.generated.resources.select_in_range
import com.lings.venera.generated.resources.select_one_or_more_archive_files_cbz_zip_7z_cb7
import com.lings.venera.generated.resources.selected_a_comics
import com.lings.venera.generated.resources.selected_c_chapters
import com.lings.venera.generated.resources.selected_c_comics
import com.lings.venera.generated.resources.send
import com.lings.venera.generated.resources.send_the_requested_host_name_during_tls_negotiation
import com.lings.venera.generated.resources.server_address
import com.lings.venera.generated.resources.server_name_indication
import com.lings.venera.generated.resources.set
import com.lings.venera.generated.resources.set_a_pin_with_at_least_four_digits_before_enabling_the_lock
import com.lings.venera.generated.resources.set_as_default
import com.lings.venera.generated.resources.set_cache_limit
import com.lings.venera.generated.resources.set_comic_source_list_url
import com.lings.venera.generated.resources.set_new_storage_path
import com.lings.venera.generated.resources.set_pin
import com.lings.venera.generated.resources.set_pin_and_enable
import com.lings.venera.generated.resources.settings
import com.lings.venera.generated.resources.settings_saved
import com.lings.venera.generated.resources.share
import com.lings.venera.generated.resources.share_sheet_opened
import com.lings.venera.generated.resources.short_retention_may_delete_recent_history_continue
import com.lings.venera.generated.resources.short_retention_warning
import com.lings.venera.generated.resources.short_retention_warning_select_again_to_confirm
import com.lings.venera.generated.resources.show_a_bookmark_badge_for_local_favorites
import com.lings.venera.generated.resources.show_all
import com.lings.venera.generated.resources.show_chapter_comments
import com.lings.venera.generated.resources.show_comments_at_chapter_end
import com.lings.venera.generated.resources.show_comments_from_the_reader
import com.lings.venera.generated.resources.show_favorite_status_on_comic_tile
import com.lings.venera.generated.resources.show_image_favorites_statistics
import com.lings.venera.generated.resources.show_local_favorites_before_network_favorites
import com.lings.venera.generated.resources.show_local_favorites_first
import com.lings.venera.generated.resources.show_page_number
import com.lings.venera.generated.resources.show_reader_status_information
import com.lings.venera.generated.resources.show_single_image_on_first_page
import com.lings.venera.generated.resources.show_system_status_bar
import com.lings.venera.generated.resources.show_the_current_and_total_page
import com.lings.venera.generated.resources.show_the_statistics_card_above_image_favorites
import com.lings.venera.generated.resources.shut_down
import com.lings.venera.generated.resources.simplified_chinese
import com.lings.venera.generated.resources.single_chapter
import com.lings.venera.generated.resources.single_chapter_comic
import com.lings.venera.generated.resources.single_comic
import com.lings.venera.generated.resources.size_in_mb
import com.lings.venera.generated.resources.size_of_comic_tile
import com.lings.venera.generated.resources.skip_setting_fields
import com.lings.venera.generated.resources.skip_setting_fields_optional
import com.lings.venera.generated.resources.skipped
import com.lings.venera.generated.resources.skipped_a
import com.lings.venera.generated.resources.some_cache_files_could_not_be_cleared_error
import com.lings.venera.generated.resources.some_legacy_data_could_not_be_migrated_stores
import com.lings.venera.generated.resources.sort
import com.lings.venera.generated.resources.sort_by
import com.lings.venera.generated.resources.source_code
import com.lings.venera.generated.resources.source_download_failed_http_status
import com.lings.venera.generated.resources.source_folder
import com.lings.venera.generated.resources.source_installation_failed
import com.lings.venera.generated.resources.standard
import com.lings.venera.generated.resources.start
import com.lings.venera.generated.resources.start_exploring_comics
import com.lings.venera.generated.resources.start_reading
import com.lings.venera.generated.resources.start_time
import com.lings.venera.generated.resources.started_count_downloads
import com.lings.venera.generated.resources.starting_venera
import com.lings.venera.generated.resources.stop_auto_page_turning
import com.lings.venera.generated.resources.storage_path_for_local_comics
import com.lings.venera.generated.resources.submit
import com.lings.venera.generated.resources.success
import com.lings.venera.generated.resources.success_a
import com.lings.venera.generated.resources.success_a_failed_b
import com.lings.venera.generated.resources.successfully_collected
import com.lings.venera.generated.resources.suggestions
import com.lings.venera.generated.resources.swap_previous_and_next_tap_areas
import com.lings.venera.generated.resources.swipe
import com.lings.venera.generated.resources.swipe_down_for_previous_chapter
import com.lings.venera.generated.resources.swipe_up_for_next_chapter
import com.lings.venera.generated.resources.sync
import com.lings.venera.generated.resources.sync_archive_config
import com.lings.venera.generated.resources.sync_archive_settings
import com.lings.venera.generated.resources.sync_archive_webdav_url_username_password_and_remote_path_with_app_data
import com.lings.venera.generated.resources.sync_data
import com.lings.venera.generated.resources.sync_failed_error
import com.lings.venera.generated.resources.synchronize_this_archive_address_through_data_sync
import com.lings.venera.generated.resources.syncing_data
import com.lings.venera.generated.resources.system
import com.lings.venera.generated.resources.system_authentication_is_preferred_and_pin_is_always_available_as_a_fallback
import com.lings.venera.generated.resources.system_authentication_is_unavailable_on_this_platform
import com.lings.venera.generated.resources.system_authentication_succeeded
import com.lings.venera.generated.resources.system_authentication_was_cancelled_or_failed
import com.lings.venera.generated.resources.tags_18abfd
import com.lings.venera.generated.resources.tags_848eed
import com.lings.venera.generated.resources.tap_screen_areas_to_turn_pages
import com.lings.venera.generated.resources.tap_to_turn_pages
import com.lings.venera.generated.resources.target_folder
import com.lings.venera.generated.resources.temporarily_zoom_the_current_image
import com.lings.venera.generated.resources.test_connection
import com.lings.venera.generated.resources.test_system_authentication
import com.lings.venera.generated.resources.test_venera_application_lock
import com.lings.venera.generated.resources.text_0_means_disabled
import com.lings.venera.generated.resources.text_continue
import com.lings.venera.generated.resources.the_app_will_check_for_updates_at_most_once_a_day
import com.lings.venera.generated.resources.the_backup_is_ready_restart_the_app_to_finish_restoring_it
import com.lings.venera.generated.resources.the_chapter_order_of_the_comic_may_have_changed_temporarily_not_supported_for_collection
import com.lings.venera.generated.resources.the_comic_is_invalid_please_long_press_to_delete_you_can_double_click_the_title_to_copy
import com.lings.venera.generated.resources.the_comic_was_not_found_in_the_followed_folder
import com.lings.venera.generated.resources.the_comic_will_be_marked_as_no_updates_as_soon_as_you_read_it
import com.lings.venera.generated.resources.the_cover_cannot_be_uncollected_here
import com.lings.venera.generated.resources.the_folder_is_linked_to_source
import com.lings.venera.generated.resources.the_number_of_pic_in_screen_for_landscape_only_gallery_mode
import com.lings.venera.generated.resources.the_number_of_pic_in_screen_for_portrait_only_gallery_mode
import com.lings.venera.generated.resources.the_source_handled_the_download_request
import com.lings.venera.generated.resources.the_url_should_point_to_a_index_json_file
import com.lings.venera.generated.resources.theme
import com.lings.venera.generated.resources.theme_color
import com.lings.venera.generated.resources.theme_mode
import com.lings.venera.generated.resources.this_chapter_has_no_images
import com.lings.venera.generated.resources.this_comic_source_has_no_favorite_folders
import com.lings.venera.generated.resources.this_is_only_used_for_cbz_archive_backup_and_restore
import com.lings.venera.generated.resources.this_week
import com.lings.venera.generated.resources.time_asc
import com.lings.venera.generated.resources.time_desc
import com.lings.venera.generated.resources.time_filter
import com.lings.venera.generated.resources.time_newest
import com.lings.venera.generated.resources.time_oldest
import com.lings.venera.generated.resources.title
import com.lings.venera.generated.resources.today
import com.lings.venera.generated.resources.tonal_spot
import com.lings.venera.generated.resources.traditional_chinese
import com.lings.venera.generated.resources.try_another_keyword_or_comic_source
import com.lings.venera.generated.resources.turn_page_by_volume_keys
import com.lings.venera.generated.resources.unable_to_copy_image
import com.lings.venera.generated.resources.unable_to_import_favorite_folder
import com.lings.venera.generated.resources.unable_to_load_image
import com.lings.venera.generated.resources.unable_to_save_folder
import com.lings.venera.generated.resources.unable_to_share_image
import com.lings.venera.generated.resources.uncollected_the_image
import com.lings.venera.generated.resources.uncompleted
import com.lings.venera.generated.resources.unfavorite
import com.lings.venera.generated.resources.uninstall
import com.lings.venera.generated.resources.uninstalled_name
import com.lings.venera.generated.resources.unknown_error
import com.lings.venera.generated.resources.unlike
import com.lings.venera.generated.resources.unlock
import com.lings.venera.generated.resources.unselected
import com.lings.venera.generated.resources.up
import com.lings.venera.generated.resources.update
import com.lings.venera.generated.resources.update_available
import com.lings.venera.generated.resources.update_comics_info
import com.lings.venera.generated.resources.update_the_page_number_by_the_latest_collection
import com.lings.venera.generated.resources.update_time
import com.lings.venera.generated.resources.updated
import com.lings.venera.generated.resources.updated_name
import com.lings.venera.generated.resources.updated_time
import com.lings.venera.generated.resources.updates
import com.lings.venera.generated.resources.updates_available
import com.lings.venera.generated.resources.updates_available_count
import com.lings.venera.generated.resources.updates_only
import com.lings.venera.generated.resources.updates_updates_count_comics
import com.lings.venera.generated.resources.updating
import com.lings.venera.generated.resources.updating_comics
import com.lings.venera.generated.resources.upload
import com.lings.venera.generated.resources.upload_complete
import com.lings.venera.generated.resources.upload_data
import com.lings.venera.generated.resources.upload_time
import com.lings.venera.generated.resources.uploaded
import com.lings.venera.generated.resources.uploaded_time
import com.lings.venera.generated.resources.uploader
import com.lings.venera.generated.resources.uploading
import com.lings.venera.generated.resources.uploading_data
import com.lings.venera.generated.resources.upvote
import com.lings.venera.generated.resources.url
import com.lings.venera.generated.resources.use_a_config_file
import com.lings.venera.generated.resources.use_a_login_method_below_to_refresh_expired_credentials
import com.lings.venera.generated.resources.use_independent_reader_settings_for_this_comic
import com.lings.venera.generated.resources.use_only_temporarily_on_a_trusted_network
import com.lings.venera.generated.resources.use_pin_to_unlock
import com.lings.venera.generated.resources.use_the_configured_proxy_for_sync_and_backup
import com.lings.venera.generated.resources.use_wallpaper_colors_on_supported_android_versions
import com.lings.venera.generated.resources.user
import com.lings.venera.generated.resources.username
import com.lings.venera.generated.resources.venera_is_a_free_and_open_source_app_for_comic_reading
import com.lings.venera.generated.resources.venera_is_a_free_and_open_source_comic_reader
import com.lings.venera.generated.resources.verify
import com.lings.venera.generated.resources.version
import com.lings.venera.generated.resources.version_version
import com.lings.venera.generated.resources.vibrant
import com.lings.venera.generated.resources.view
import com.lings.venera.generated.resources.view_and_export_application_logs
import com.lings.venera.generated.resources.view_detail
import com.lings.venera.generated.resources.view_favorites_from_this_source_account
import com.lings.venera.generated.resources.view_list
import com.lings.venera.generated.resources.view_more
import com.lings.venera.generated.resources.view_source_ranking
import com.lings.venera.generated.resources.view_the_project_license
import com.lings.venera.generated.resources.view_the_source_code_on_github
import com.lings.venera.generated.resources.wait_for_the_upload_to_finish_or_shut_down_now
import com.lings.venera.generated.resources.waiting_for_comic_source
import com.lings.venera.generated.resources.warning
import com.lings.venera.generated.resources.webdav_proxy
import com.lings.venera.generated.resources.webtoon
import com.lings.venera.generated.resources.webview_is_not_available
import com.lings.venera.generated.resources.when_sync_data_skip_certain_setting_fields_which_means_these_won_t_be_uploaded_override
import com.lings.venera.generated.resources.when_using_continuous_top_to_bottom_mode
import com.lings.venera.generated.resources.white
import com.lings.venera.generated.resources.write_a_comment
import com.lings.venera.generated.resources.yesterday
import com.lings.venera.generated.resources.zoom_the_current_image
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource

fun uiStringResource(key: String): StringResource? =
    when (key) {
        "Home" -> Res.string.home
        "Favorites" -> Res.string.favorites
        "Explore" -> Res.string.explore
        "Categories" -> Res.string.categories
        "Settings" -> Res.string.settings
        "Search" -> Res.string.search
        "History" -> Res.string.history
        "Local" -> Res.string.local
        "Import" -> Res.string.import
        "Comic Source" -> Res.string.comic_source
        "URL" -> Res.string.url
        "More" -> Res.string.more_4bab2d
        "View the source code on GitHub" -> Res.string.view_the_source_code_on_github
        "Accounts" -> Res.string.accounts
        "Select a directory which contains the comic files." -> Res.string.select_a_directory_which_contains_the_comic_files
        "Import Comics" -> Res.string.import_comics
        "Single Comic" -> Res.string.single_comic
        "Multiple Comics" -> Res.string.multiple_comics
        "help" -> Res.string.help_92005e
        "Select" -> Res.string.select
        "Selected @a comics" -> Res.string.selected_a_comics
        "Imported @a comics, loaded @b pages, received @c comics" -> Res.string.imported_a_comics_loaded_b_pages_received_c_comics
        "Downloading" -> Res.string.downloading
        "Back" -> Res.string.back
        "Delete" -> Res.string.delete
        "Full Screen" -> Res.string.full_screen
        "Auto Page Turning" -> Res.string.auto_page_turning
        "Stop Auto Page Turning" -> Res.string.stop_auto_page_turning
        "Chapters" -> Res.string.chapters
        "Save Image" -> Res.string.save_image
        "Share" -> Res.string.share
        "Details" -> Res.string.details
        "Copy Title" -> Res.string.copy_title
        "Add to favorites" -> Res.string.add_to_favorites
        "Error" -> Res.string.error
        "Unknown error" -> Res.string.unknown_error
        "Retry" -> Res.string.retry
        "Folders" -> Res.string.folders
        "Delete Folder" -> Res.string.delete_folder_28807e
        "Rename" -> Res.string.rename
        "Reorder" -> Res.string.reorder
        "Network" -> Res.string.network
        "more" -> Res.string.more_e7c95b
        "Select a folder" -> Res.string.select_a_folder
        "Folder" -> Res.string.folder
        "Confirm" -> Res.string.confirm
        "Reversed successfully" -> Res.string.reversed_successfully
        "Remove comic from favorite?" -> Res.string.remove_comic_from_favorite
        "Unfavorite" -> Res.string.unfavorite
        "Remove this comic from all favorite folders?" -> Res.string.remove_this_comic_from_all_favorite_folders
        "Remove @c comics from all favorite folders?" -> Res.string.remove_c_comics_from_all_favorite_folders
        "Move" -> Res.string.move
        "Move to folder" -> Res.string.move_to_folder
        "Copy to folder" -> Res.string.copy_to_folder
        "Delete Comic" -> Res.string.delete_comic
        "Jump to Detail" -> Res.string.jump_to_detail
        "Delete @c comics?" -> Res.string.delete_c_comics
        "Add comic source" -> Res.string.add_comic_source
        "Delete comic source '@n' ?" -> Res.string.delete_comic_source_n
        "Select file" -> Res.string.select_file_63f72d
        "View list" -> Res.string.view_list
        "Open help" -> Res.string.open_help
        "Open in Browser" -> Res.string.open_in_browser
        "Check updates" -> Res.string.check_updates
        "Edit" -> Res.string.edit
        "Update" -> Res.string.update
        "Log in" -> Res.string.log_in
        "Log out" -> Res.string.log_out
        "Re-login" -> Res.string.re_login
        "Click if login expired" -> Res.string.click_if_login_expired
        "Login" -> Res.string.login
        "Username" -> Res.string.username
        "Password" -> Res.string.password
        "Continue" -> Res.string.text_continue
        "Create Account" -> Res.string.create_account
        "Next" -> Res.string.next
        "Login with webview" -> Res.string.login_with_webview
        "Login is not supported" -> Res.string.login_is_not_supported
        "Cookies" -> Res.string.cookies
        "Logging in" -> Res.string.logging_in
        "Invalid cookies" -> Res.string.invalid_cookies
        "Preparing browser" -> Res.string.preparing_browser
        "Webview is not available" -> Res.string.webview_is_not_available
        "Restart the app to finish browser installation" -> Res.string.restart_the_app_to_finish_browser_installation
        "Read" -> Res.string.read
        "Completed" -> Res.string.completed
        "UnCompleted" -> Res.string.uncompleted
        "Filter reading status" -> Res.string.filter_reading_status
        "Download" -> Res.string.download
        "Favorite" -> Res.string.favorite
        "Comments" -> Res.string.comments
        "Information" -> Res.string.information
        "Uploader" -> Res.string.uploader
        "Uploaded" -> Res.string.uploaded
        "Updated" -> Res.string.updated
        "Rating" -> Res.string.rating
        "Likes" -> Res.string.likes
        "Upload Time" -> Res.string.upload_time
        "Preview" -> Res.string.preview
        "Comment" -> Res.string.comment
        "Submit" -> Res.string.submit
        "Add" -> Res.string.add
        "Related" -> Res.string.related
        "New Folder" -> Res.string.new_folder
        "Reading" -> Res.string.reading
        "Appearance" -> Res.string.appearance
        "Network Favorites" -> Res.string.network_favorites
        "Local Favorites" -> Res.string.local_favorites
        "Show local favorites before network favorites" -> Res.string.show_local_favorites_before_network_favorites
        "Auto close favorite panel after operation" -> Res.string.auto_close_favorite_panel_after_operation
        "Auto favorite cover when adding favorite" -> Res.string.auto_favorite_cover_when_adding_favorite
        "APP" -> Res.string.app_aa1606
        "About" -> Res.string.about
        "Source Code" -> Res.string.source_code
        "Debug" -> Res.string.debug
        "Theme" -> Res.string.theme
        "Palette style" -> Res.string.palette_style
        "Choose how theme colors are generated" -> Res.string.choose_how_theme_colors_are_generated
        "Color specification" -> Res.string.color_specification
        "Choose the color generation specification" -> Res.string.choose_the_color_generation_specification
        "Tonal Spot" -> Res.string.tonal_spot
        "Neutral" -> Res.string.neutral
        "Vibrant" -> Res.string.vibrant
        "Expressive" -> Res.string.expressive
        "Rainbow" -> Res.string.rainbow
        "Fruit Salad" -> Res.string.fruit_salad
        "Monochrome" -> Res.string.monochrome
        "Fidelity" -> Res.string.fidelity
        "Comic Display" -> Res.string.comic_display
        "Display mode of comic tile" -> Res.string.display_mode_of_comic_tile
        "Detailed" -> Res.string.detailed
        "Description" -> Res.string.description
        "Brief" -> Res.string.brief
        "Size of comic tile" -> Res.string.size_of_comic_tile
        "Explore Pages" -> Res.string.explore_pages
        "Category Pages" -> Res.string.category_pages
        "Show favorite status on comic tile" -> Res.string.show_favorite_status_on_comic_tile
        "Keyword blocking" -> Res.string.keyword_blocking
        "Comment keyword blocking" -> Res.string.comment_keyword_blocking
        "Tap to turn Pages" -> Res.string.tap_to_turn_pages
        "Page animation" -> Res.string.page_animation
        "Reading mode" -> Res.string.reading_mode
        "Gallery (Left to Right)" -> Res.string.gallery_left_to_right
        "Gallery (Right to Left)" -> Res.string.gallery_right_to_left
        "Gallery (Top to Bottom)" -> Res.string.gallery_top_to_bottom
        "Continuous (Left to Right)" -> Res.string.continuous_left_to_right
        "Continuous (Right to Left)" -> Res.string.continuous_right_to_left
        "Continuous (Top to Bottom)" -> Res.string.continuous_top_to_bottom
        "Auto page turning interval" -> Res.string.auto_page_turning_interval
        "The number of pic in screen for landscape (Only Gallery Mode)" -> Res.string.the_number_of_pic_in_screen_for_landscape_only_gallery_mode
        "The number of pic in screen for portrait (Only Gallery Mode)" -> Res.string.the_number_of_pic_in_screen_for_portrait_only_gallery_mode
        "Theme Mode" -> Res.string.theme_mode
        "System" -> Res.string.system
        "Light" -> Res.string.light
        "Dark" -> Res.string.dark
        "Theme Color" -> Res.string.theme_color
        "Dynamic color" -> Res.string.dynamic_color
        "Use wallpaper colors on supported Android versions" -> Res.string.use_wallpaper_colors_on_supported_android_versions
        "Blur effects" -> Res.string.blur_effects
        "Blur navigation and elevated surfaces when supported" -> Res.string.blur_navigation_and_elevated_surfaces_when_supported
        "Red" -> Res.string.red
        "Pink" -> Res.string.pink
        "Purple" -> Res.string.purple
        "Green" -> Res.string.green
        "Orange" -> Res.string.orange
        "Blue" -> Res.string.blue
        "White" -> Res.string.white
        "App" -> Res.string.app_fc4a69
        "Data" -> Res.string.data
        "Storage Path for local comics" -> Res.string.storage_path_for_local_comics
        "Set New Storage Path" -> Res.string.set_new_storage_path
        "Set" -> Res.string.set
        "Cache Size" -> Res.string.cache_size
        "Clear Cache" -> Res.string.clear_cache
        "Clear" -> Res.string.clear
        "Log" -> Res.string.log
        "Open Log" -> Res.string.open_log
        "Open" -> Res.string.open
        "User" -> Res.string.user
        "Language" -> Res.string.language
        "Proxy" -> Res.string.proxy
        "WebDAV Proxy" -> Res.string.webdav_proxy
        "Venera is a free and open-source app for comic reading." -> Res.string.venera_is_a_free_and_open_source_app_for_comic_reading
        "Check for updates" -> Res.string.check_for_updates
        "Check" -> Res.string.check
        "Network Favorite Pages" -> Res.string.network_favorite_pages
        "Block" -> Res.string.block
        "Read Later" -> Res.string.read_later
        "Remove from Read Later" -> Res.string.remove_from_read_later
        "No items" -> Res.string.no_items
        "Are you sure you want to clear your read later list?" -> Res.string.are_you_sure_you_want_to_clear_your_read_later_list
        "Add new favorite to" -> Res.string.add_new_favorite_to
        "Move favorite after reading" -> Res.string.move_favorite_after_reading
        "Delete folder?" -> Res.string.delete_folder_e556e7
        "Delete folder '@f' ?" -> Res.string.delete_folder_f
        "Import from file" -> Res.string.import_from_file
        "Failed to import" -> Res.string.failed_to_import
        "Cache Limit" -> Res.string.cache_limit
        "Auto Clear History" -> Res.string.auto_clear_history
        "0 means disabled" -> Res.string.text_0_means_disabled
        "Short retention warning" -> Res.string.short_retention_warning
        "Set Cache Limit" -> Res.string.set_cache_limit
        "Size in MB" -> Res.string.size_in_mb
        "Select a directory which contains the comic directories." -> Res.string.select_a_directory_which_contains_the_comic_directories
        "Help" -> Res.string.help_c47ae1
        "Export as cbz" -> Res.string.export_as_cbz
        "Select an archive file (cbz, zip, 7z, cb7)" -> Res.string.select_an_archive_file_cbz_zip_7z_cb7
        "An archive file" -> Res.string.an_archive_file
        "Fullscreen" -> Res.string.fullscreen
        "Exit" -> Res.string.exit
        "View more" -> Res.string.view_more
        "Sort" -> Res.string.sort
        "Name" -> Res.string.name_709a23
        "Date" -> Res.string.date
        "Date Desc" -> Res.string.date_desc
        "Start" -> Res.string.start
        "Export App Data" -> Res.string.export_app_data
        "Import App Data" -> Res.string.import_app_data
        "Previous Version Data" -> Res.string.previous_version_data
        "Import Previous Version Data" -> Res.string.import_previous_version_data
        "Scan this device for data left by the previous Venera installation." -> Res.string.scan_this_device_for_data_left_by_the_previous_venera_installation
        "Import settings, sources, favorites, history, downloads, and local comics from the previous installation?" -> Res.string.import_settings_sources_favorites_history_downloads_and_local_comics_from_the_pr_90b1047f
        "Imported @count items from previous version" -> Res.string.imported_count_items_from_previous_version
        "Imported @count items; failed: @stores" -> Res.string.imported_count_items_failed_stores
        "Restart the app to apply imported storage and security settings." -> Res.string.restart_the_app_to_apply_imported_storage_and_security_settings
        "No previous version data was found" -> Res.string.no_previous_version_data_was_found
        "Application is not ready" -> Res.string.application_is_not_ready
        "Export" -> Res.string.export
        "Download Threads" -> Res.string.download_threads
        "Update Time" -> Res.string.update_time
        "Copy ID" -> Res.string.copy_id
        "Copy URL" -> Res.string.copy_url
        "Create" -> Res.string.create
        "Folder Name" -> Res.string.folder_name
        "Ranking" -> Res.string.ranking
        "Download Selected" -> Res.string.download_selected
        "Download All" -> Res.string.download_all
        "Order" -> Res.string.order
        "minAppVersion @version is required" -> Res.string.minappversion_version_is_required
        "Remove" -> Res.string.remove
        "Long press to zoom" -> Res.string.long_press_to_zoom
        "Updates Available" -> Res.string.updates_available
        "Unselected" -> Res.string.unselected
        "Long press and drag to reorder." -> Res.string.long_press_and_drag_to_reorder
        "Limit image width" -> Res.string.limit_image_width
        "When using Continuous(Top to Bottom) mode" -> Res.string.when_using_continuous_top_to_bottom_mode
        "Open link" -> Res.string.open_link
        "Comic source not found: @s" -> Res.string.comic_source_not_found_s
        "Open comic" -> Res.string.open_comic
        "Move To First" -> Res.string.move_to_first
        "Cancel" -> Res.string.cancel
        "Paused" -> Res.string.paused
        "Pause" -> Res.string.pause
        "Operation" -> Res.string.operation
        "Upload" -> Res.string.upload
        "Saved" -> Res.string.saved
        "Saved Failed" -> Res.string.saved_failed
        "Sync Data" -> Res.string.sync_data
        "Syncing Data" -> Res.string.syncing_data
        "Downloading data..." -> Res.string.downloading_data
        "Last sync failed" -> Res.string.last_sync_failed
        "Not synced yet" -> Res.string.not_synced_yet
        "Last synced" -> Res.string.last_synced
        "Test Connection" -> Res.string.test_connection
        "Connection successful" -> Res.string.connection_successful
        "Data Sync" -> Res.string.data_sync
        "Skip Setting Fields" -> Res.string.skip_setting_fields
        "Skip Setting Fields (Optional)" -> Res.string.skip_setting_fields_optional
        "When sync data, skip certain setting fields, which means these won't be uploaded / override." -> Res.string.when_sync_data_skip_certain_setting_fields_which_means_these_won_t_be_uploaded_override
        "See source code for available fields." -> Res.string.see_source_code_for_available_fields
        "Quick Favorite" -> Res.string.quick_favorite
        "Long press on the favorite button to quickly add to this folder" -> Res.string.long_press_on_the_favorite_button_to_quickly_add_to_this_folder
        "Added" -> Res.string.added
        "Turn page by volume keys" -> Res.string.turn_page_by_volume_keys
        "Display time & battery info in reader" -> Res.string.display_time_battery_info_in_reader
        "EhViewer downloads" -> Res.string.ehviewer_downloads
        "Select an EhViewer database and a download folder." -> Res.string.select_an_ehviewer_database_and_a_download_folder
        "(EhViewer)Default" -> Res.string.ehviewer_default
        "If you import an EhViewer's database, program will automatically create folders according to the download label in that database." -> Res.string.if_you_import_an_ehviewer_s_database_program_will_automatically_create_folders_a_f7d6540c
        "Restore local downloads" -> Res.string.restore_local_downloads
        "Scan the current local path and restore the local database." -> Res.string.scan_the_current_local_path_and_restore_the_local_database
        "Local path not found" -> Res.string.local_path_not_found
        "Multi-Select" -> Res.string.multi_select
        "Exit Multi-Select" -> Res.string.exit_multi_select
        "Selected @c comics" -> Res.string.selected_c_comics
        "Selected @c chapters" -> Res.string.selected_c_chapters
        "Select All" -> Res.string.select_all
        "Deselect" -> Res.string.deselect
        "Invert Selection" -> Res.string.invert_selection
        "Select in range" -> Res.string.select_in_range
        "Finished" -> Res.string.finished
        "Updating" -> Res.string.updating
        "Update Comics Info" -> Res.string.update_comics_info
        "Create Folder" -> Res.string.create_folder
        "Select an image on screen" -> Res.string.select_an_image_on_screen
        "Added @count comics to download queue." -> Res.string.added_count_comics_to_download_queue
        "Authorization Required" -> Res.string.authorization_required
        "Sync" -> Res.string.sync
        "The folder is Linked to @source" -> Res.string.the_folder_is_linked_to_source
        "Source Folder" -> Res.string.source_folder
        "Use a config file" -> Res.string.use_a_config_file
        "Comic Source list" -> Res.string.comic_source_list
        "View" -> Res.string.view
        "Copy" -> Res.string.copy
        "Copy Link" -> Res.string.copy_link
        "Copied" -> Res.string.copied
        "Search History" -> Res.string.search_history
        "Clear Search History" -> Res.string.clear_search_history
        "Search in" -> Res.string.search_in
        "Clear History" -> Res.string.clear_history
        "Are you sure you want to clear your history?" -> Res.string.are_you_sure_you_want_to_clear_your_history
        "Delete @count selected items?" -> Res.string.delete_count_selected_items
        "Remove all finished download records?" -> Res.string.remove_all_finished_download_records
        "Remove this download record?" -> Res.string.remove_this_download_record
        "Clear Logs" -> Res.string.clear_logs
        "Clear all logs?" -> Res.string.clear_all_logs
        "Clear all cached images?" -> Res.string.clear_all_cached_images
        "Delete @count selected archives?" -> Res.string.delete_count_selected_archives
        "Delete @count selected images?" -> Res.string.delete_count_selected_images
        "Delete all unavailable local favorite items?" -> Res.string.delete_all_unavailable_local_favorite_items_ea78e5
        "Delete this favorite image?" -> Res.string.delete_this_favorite_image
        "Delete unavailable favorites" -> Res.string.delete_unavailable_favorites
        "Disable application lock" -> Res.string.disable_application_lock
        "Disable application lock and remove the saved PIN?" -> Res.string.disable_application_lock_and_remove_the_saved_pin
        "Restart Required" -> Res.string.restart_required
        "Short retention may delete recent history. Continue?" -> Res.string.short_retention_may_delete_recent_history_continue
        "Log out from this comic source account?" -> Res.string.log_out_from_this_comic_source_account
        "No Explore Pages" -> Res.string.no_explore_pages
        "Please add some sources" -> Res.string.please_add_some_sources
        "Please check your settings" -> Res.string.please_check_your_settings
        "No Category Pages" -> Res.string.no_category_pages
        "Group @group" -> Res.string.group_group
        "Chapter @ep" -> Res.string.chapter_ep
        "Page @page" -> Res.string.page_page
        "Remove local favorite and history" -> Res.string.remove_local_favorite_and_history
        "Also remove files on disk" -> Res.string.also_remove_files_on_disk
        "Copy to app local path" -> Res.string.copy_to_app_local_path
        "Delete all unavailable local favorite items" -> Res.string.delete_all_unavailable_local_favorite_items_584576
        "Deleted @a favorite items" -> Res.string.deleted_a_favorite_items_2b3086
        "Deleted @a favorite items." -> Res.string.deleted_a_favorite_items_6d655a
        "New version available" -> Res.string.new_version_available
        "A new version is available. Do you want to update now?" -> Res.string.a_new_version_is_available_do_you_want_to_update_now
        "No new version available" -> Res.string.no_new_version_available
        "Export as pdf" -> Res.string.export_as_pdf
        "Export as epub" -> Res.string.export_as_epub
        "Entire comic" -> Res.string.entire_comic
        "Select chapters" -> Res.string.select_chapters
        "Aggregated Search" -> Res.string.aggregated_search
        "Local comic collection is not supported at present" -> Res.string.local_comic_collection_is_not_supported_at_present
        "The cover cannot be uncollected here" -> Res.string.the_cover_cannot_be_uncollected_here
        "Uncollected the image" -> Res.string.uncollected_the_image
        "Successfully collected" -> Res.string.successfully_collected
        "Collect the image" -> Res.string.collect_the_image
        "Quick collect image" -> Res.string.quick_collect_image
        "Not enable" -> Res.string.not_enable
        "Double Tap" -> Res.string.double_tap
        "Swipe" -> Res.string.swipe
        "On the image browsing page, you can quickly collect images by sliding horizontally or vertically according to your reading mode" -> Res.string.on_the_image_browsing_page_you_can_quickly_collect_images_by_sliding_horizontall_6e9203e3
        "Calculate your favorite from @a comics and @b images" -> Res.string.calculate_your_favorite_from_a_comics_and_b_images
        "After the parentheses are the number of pictures or the number of pictures compared to the number of comic pages" -> Res.string.after_the_parentheses_are_the_number_of_pictures_or_the_number_of_pictures_compa_35171429
        "The chapter order of the comic may have changed, temporarily not supported for collection" -> Res.string.the_chapter_order_of_the_comic_may_have_changed_temporarily_not_supported_for_collection
        "Author: " -> Res.string.author_2a37f4
        "Tags: " -> Res.string.tags_18abfd
        "Comics(number): " -> Res.string.comics_number
        "Comics(percentage): " -> Res.string.comics_percentage
        "Time Filter" -> Res.string.time_filter
        "Image Favorites Greater Than" -> Res.string.image_favorites_greater_than
        "Collection time" -> Res.string.collection_time
        "favoritesCompareComicPages" -> Res.string.favoritescomparecomicpages
        "Cover" -> Res.string.cover
        "Page @a" -> Res.string.page_a
        "Time Asc" -> Res.string.time_asc
        "Time Desc" -> Res.string.time_desc
        "Favorite Num" -> Res.string.favorite_num
        "Favorite Num Compare Comic Pages" -> Res.string.favorite_num_compare_comic_pages
        "All" -> Res.string.all
        "Last Week" -> Res.string.last_week
        "Last Month" -> Res.string.last_month
        "Last Half Year" -> Res.string.last_half_year
        "Last Year" -> Res.string.last_year
        "Filter" -> Res.string.filter
        "Sort by" -> Res.string.sort_by
        "Default" -> Res.string.default
        "Name Asc" -> Res.string.name_asc
        "Name Desc" -> Res.string.name_desc
        "Time Newest" -> Res.string.time_newest
        "Time Oldest" -> Res.string.time_oldest
        "Author" -> Res.string.author_5fda23
        "Image Favorites" -> Res.string.image_favorites
        "Show image favorites statistics" -> Res.string.show_image_favorites_statistics
        "Title" -> Res.string.title
        "@a Cover" -> Res.string.a_cover
        "Photo View" -> Res.string.photo_view
        "Delete @a images" -> Res.string.delete_a_images
        "Gallery View" -> Res.string.gallery_view
        "@a - @b" -> Res.string.a_b
        "Update the page number by the latest collection" -> Res.string.update_the_page_number_by_the_latest_collection
        "Copy the title successfully" -> Res.string.copy_the_title_successfully
        "The comic is invalid, please long press to delete, you can double click the title to copy" -> Res.string.the_comic_is_invalid_please_long_press_to_delete_you_can_double_click_the_title_to_copy
        "No search results found" -> Res.string.no_search_results_found
        "Added @c comics to download queue." -> Res.string.added_c_comics_to_download_queue
        "Download started" -> Res.string.download_started
        "@a and @b more" -> Res.string.a_and_b_more
        "Click favorite" -> Res.string.click_favorite
        "End" -> Res.string.end
        "None" -> Res.string.none
        "View Detail" -> Res.string.view_detail
        "Select a directory which contains multiple archive files." -> Res.string.select_a_directory_which_contains_multiple_archive_files
        "Multiple archive files" -> Res.string.multiple_archive_files
        "No valid comics found" -> Res.string.no_valid_comics_found
        "Enable DNS Overrides" -> Res.string.enable_dns_overrides
        "DNS Overrides" -> Res.string.dns_overrides
        "Custom Image Processing" -> Res.string.custom_image_processing
        "Enable" -> Res.string.enable
        "Aggregated" -> Res.string.aggregated
        "Default Search Target" -> Res.string.default_search_target
        "Auto Language Filters" -> Res.string.auto_language_filters
        "Check for updates on startup" -> Res.string.check_for_updates_on_startup
        "Start Time" -> Res.string.start_time
        "End Time" -> Res.string.end_time
        "Custom" -> Res.string.custom
        "Reset" -> Res.string.reset
        "Tags" -> Res.string.tags_848eed
        "Authors" -> Res.string.authors
        "Comics" -> Res.string.comics
        "Imported @a comics" -> Res.string.imported_a_comics
        "New Version" -> Res.string.new_version
        "@c updates" -> Res.string.c_updates
        "No updates" -> Res.string.no_updates
        "Set comic source list url" -> Res.string.set_comic_source_list_url
        "Deselect All" -> Res.string.deselect_all
        "Add keyword" -> Res.string.add_keyword
        "Keyword" -> Res.string.keyword
        "Manage" -> Res.string.manage
        "Verify" -> Res.string.verify
        "Cloudflare verification required" -> Res.string.cloudflare_verification_required
        "Success" -> Res.string.success
        "Compressing" -> Res.string.compressing
        "Exporting" -> Res.string.exporting
        "Search Sources" -> Res.string.search_sources
        "Removed" -> Res.string.removed
        "Added to favorites" -> Res.string.added_to_favorites
        "Not added" -> Res.string.not_added
        "Create a folder" -> Res.string.create_a_folder
        "Created successfully" -> Res.string.created_successfully
        "name" -> Res.string.name_6ae999
        "Reverse tap to turn Pages" -> Res.string.reverse_tap_to_turn_pages
        "Show all" -> Res.string.show_all
        "Collapse" -> Res.string.collapse
        "Number of images preloaded" -> Res.string.number_of_images_preloaded
        "Ascending" -> Res.string.ascending
        "Descending" -> Res.string.descending
        "Last Reading" -> Res.string.last_reading
        "Replies" -> Res.string.replies
        "Upvote" -> Res.string.upvote
        "Downvote" -> Res.string.downvote
        "Follow Updates" -> Res.string.follow_updates
        "Select a folder to follow updates first" -> Res.string.select_a_folder_to_follow_updates_first
        "The comic was not found in the followed folder" -> Res.string.the_comic_was_not_found_in_the_followed_folder
        "Not Configured" -> Res.string.not_configured
        "Choose a folder to follow updates." -> Res.string.choose_a_folder_to_follow_updates
        "Choose Folder" -> Res.string.choose_folder
        "No folders available" -> Res.string.no_folders_available
        "Updating comics..." -> Res.string.updating_comics
        "Automatic update checking enabled." -> Res.string.automatic_update_checking_enabled
        "The app will check for updates at most once a day." -> Res.string.the_app_will_check_for_updates_at_most_once_a_day
        "Change Folder" -> Res.string.change_folder_5288ad
        "Check Now" -> Res.string.check_now_90a6ca
        "Updates" -> Res.string.updates
        "No updates found" -> Res.string.no_updates_found
        "All Comics" -> Res.string.all_comics
        "The comic will be marked as no updates as soon as you read it." -> Res.string.the_comic_will_be_marked_as_no_updates_as_soon_as_you_read_it
        "Disable" -> Res.string.disable
        "Once the operation is successful, app will automatically sync data with the server." -> Res.string.once_the_operation_is_successful_app_will_automatically_sync_data_with_the_server
        "Cache cleared" -> Res.string.cache_cleared
        "Disabled" -> Res.string.disabled
        "Auto Sync Data" -> Res.string.auto_sync_data
        "Mark all as read" -> Res.string.mark_all_as_read
        "Do you want to mark all as read?" -> Res.string.do_you_want_to_mark_all_as_read
        "Swipe down for previous chapter" -> Res.string.swipe_down_for_previous_chapter
        "Swipe up for next chapter" -> Res.string.swipe_up_for_next_chapter
        "Initial Page" -> Res.string.initial_page
        "Home Page" -> Res.string.home_page
        "Favorites Page" -> Res.string.favorites_page
        "Explore Page" -> Res.string.explore_page
        "Categories Page" -> Res.string.categories_page
        "Convert to local" -> Res.string.convert_to_local
        "Refresh" -> Res.string.refresh
        "Refresh Info" -> Res.string.refresh_info
        "Refresh Success" -> Res.string.refresh_success
        "Refresh Failed" -> Res.string.refresh_failed
        "Refresh All Histories" -> Res.string.refresh_all_histories
        "Refreshing Histories" -> Res.string.refreshing_histories
        "Refresh Completed: Success @success, Failed @failed, Skipped @skipped" -> Res.string.refresh_completed_success_success_failed_failed_skipped_skipped
        "Close" -> Res.string.close
        "Paging" -> Res.string.paging
        "Continuous" -> Res.string.continuous
        "Display mode of comic list" -> Res.string.display_mode_of_comic_list
        "Show Page Number" -> Res.string.show_page_number
        "Show Chapter Comments" -> Res.string.show_chapter_comments
        "Show Comments at Chapter End" -> Res.string.show_comments_at_chapter_end
        "No comments yet" -> Res.string.no_comments_yet
        "Chapter Comments" -> Res.string.chapter_comments
        "Jump to page" -> Res.string.jump_to_page
        "Page" -> Res.string.page
        "Jump" -> Res.string.jump
        "Copy Image" -> Res.string.copy_image
        "A valid WebDav directory URL" -> Res.string.a_valid_webdav_directory_url
        "Shut Down" -> Res.string.shut_down
        "Uploading data..." -> Res.string.uploading_data
        "Wait for the upload to finish, or shut down now." -> Res.string.wait_for_the_upload_to_finish_or_shut_down_now
        "Pull down to refresh" -> Res.string.pull_down_to_refresh
        "Release to refresh" -> Res.string.release_to_refresh
        "Refreshing..." -> Res.string.refreshing
        "Refreshed successfully" -> Res.string.refreshed_successfully
        "Waiting for comic source" -> Res.string.waiting_for_comic_source
        "Pages" -> Res.string.pages
        "Long press zoom position" -> Res.string.long_press_zoom_position
        "Press position" -> Res.string.press_position
        "Screen center" -> Res.string.screen_center
        "Suggestions" -> Res.string.suggestions
        "Do not report any issues related to sources to App repo." -> Res.string.do_not_report_any_issues_related_to_sources_to_app_repo
        "Show single image on first page" -> Res.string.show_single_image_on_first_page
        "Show system status bar" -> Res.string.show_system_status_bar
        "Click to select an image" -> Res.string.click_to_select_an_image
        "Repo URL" -> Res.string.repo_url
        "The URL should point to a 'index.json' file" -> Res.string.the_url_should_point_to_a_index_json_file
        "Double tap to zoom" -> Res.string.double_tap_to_zoom
        "Clear Unfavorited" -> Res.string.clear_unfavorited
        "Reverse" -> Res.string.reverse
        "Delete Chapters" -> Res.string.delete_chapters
        "Open Folder" -> Res.string.open_folder
        "Path copied to clipboard" -> Res.string.path_copied_to_clipboard
        "Reverse default chapter order" -> Res.string.reverse_default_chapter_order
        "Reload Configs" -> Res.string.reload_configs
        "Reload" -> Res.string.reload
        "Disable Length Limitation" -> Res.string.disable_length_limitation
        "Only valid for this run" -> Res.string.only_valid_for_this_run
        "Logs" -> Res.string.logs
        "Export logs" -> Res.string.export_logs
        "Clear specific reader settings for all comics" -> Res.string.clear_specific_reader_settings_for_all_comics
        "Clear specific reader settings for this comic" -> Res.string.clear_specific_reader_settings_for_this_comic
        "Enable comic specific settings" -> Res.string.enable_comic_specific_settings
        "Clear specific reader settings for this device" -> Res.string.clear_specific_reader_settings_for_this_device
        "Enable device specific settings" -> Res.string.enable_device_specific_settings
        "Ignore Certificate Errors" -> Res.string.ignore_certificate_errors
        "Mouse scroll speed" -> Res.string.mouse_scroll_speed
        "Earlier" -> Res.string.earlier
        "This Week" -> Res.string.this_week
        "Today" -> Res.string.today
        "Yesterday" -> Res.string.yesterday
        "Migrate Comics" -> Res.string.migrate_comics
        "Migrate All" -> Res.string.migrate_all
        "Migrate Selected" -> Res.string.migrate_selected
        "No comics to migrate" -> Res.string.no_comics_to_migrate
        "Migration completed" -> Res.string.migration_completed
        "Migration failed" -> Res.string.migration_failed
        "Select a .venera-comics file to import." -> Res.string.select_a_venera_comics_file_to_import
        "Import Result" -> Res.string.import_result
        "Imported" -> Res.string.imported
        "Skipped" -> Res.string.skipped
        "Errors" -> Res.string.errors
        "OK" -> Res.string.ok
        "Select File" -> Res.string.select_file_5c0c87
        "Import failed" -> Res.string.import_failed
        "Import Migrated Comics" -> Res.string.import_migrated_comics
        "Migrate" -> Res.string.migrate
        "Comic Archive" -> Res.string.comic_archive
        "Comic Archive Backup" -> Res.string.comic_archive_backup
        "Archive to WebDAV" -> Res.string.archive_to_webdav
        "Backup Complete" -> Res.string.backup_complete
        "No archive files" -> Res.string.no_archive_files
        "Download and Import" -> Res.string.download_and_import
        "Delete selected archive files?" -> Res.string.delete_selected_archive_files
        "This is only used for CBZ archive backup and restore." -> Res.string.this_is_only_used_for_cbz_archive_backup_and_restore
        "@a archives · @b" -> Res.string.a_archives_b
        "Latest" -> Res.string.latest
        "Success: @a" -> Res.string.success_a
        "Skipped: @a" -> Res.string.skipped_a
        "Failed: @a" -> Res.string.failed_a
        "Success: @a, Failed: @b" -> Res.string.success_a_failed_b
        "Deleted: @a, Failed: @b" -> Res.string.deleted_a_failed_b
        "Sync archive config" -> Res.string.sync_archive_config
        "Sync archive WebDAV URL, username, password and remote path with app data." -> Res.string.sync_archive_webdav_url_username_password_and_remote_path_with_app_data
        "Comment font size" -> Res.string.comment_font_size
        "Higher values use more memory" -> Res.string.higher_values_use_more_memory
        "Set PIN" -> Res.string.set_pin
        "Enter PIN" -> Res.string.enter_pin
        "Re-enter PIN" -> Res.string.re_enter_pin
        "Confirm PIN" -> Res.string.confirm_pin
        "PINs do not match" -> Res.string.pins_do_not_match
        "PIN set" -> Res.string.pin_set
        "PIN cleared" -> Res.string.pin_cleared
        "Clear PIN" -> Res.string.clear_pin
        "Incorrect PIN" -> Res.string.incorrect_pin
        "Authentication failed, try PIN" -> Res.string.authentication_failed_try_pin
        "Change" -> Res.string.change
        "PIN is stored locally and cannot be recovered. If forgotten, app data must be cleared." -> Res.string.pin_is_stored_locally_and_cannot_be_recovered_if_forgotten_app_data_must_be_cleared
        "Use PIN to unlock" -> Res.string.use_pin_to_unlock
        "About PIN" -> Res.string.about_pin
        "Navigation" -> Res.string.navigation
        "Bottom navigation style" -> Res.string.bottom_navigation_style
        "Choose how the main destinations are displayed" -> Res.string.choose_how_the_main_destinations_are_displayed
        "Standard" -> Res.string.standard
        "Compact" -> Res.string.compact
        "Floating" -> Res.string.floating
        "Version @version" -> Res.string.version_version
        "Venera is a free and open-source comic reader." -> Res.string.venera_is_a_free_and_open_source_comic_reader
        "Project" -> Res.string.project
        "Report an issue" -> Res.string.report_an_issue
        "Open the issue tracker" -> Res.string.open_the_issue_tracker
        "Open-source licenses" -> Res.string.open_source_licenses
        "View the project license" -> Res.string.view_the_project_license
        "Current version is @version" -> Res.string.current_version_is_version
        "Release history" -> Res.string.release_history
        "; @count errors" -> Res.string.count_errors
        "; @failed failed" -> Res.string.failed_failed
        "@count chapters" -> Res.string.count_chapters
        "@count comics" -> Res.string.count_comics
        "@count favorite images" -> Res.string.count_favorite_images
        "@count likes" -> Res.string.count_likes
        "@count pages" -> Res.string.count_pages
        "@updates updates · @count comics" -> Res.string.updates_updates_count_comics
        "Account" -> Res.string.account
        "Add to default favorite folder" -> Res.string.add_to_default_favorite_folder
        "Added @count comics to favorites" -> Res.string.added_count_comics_to_favorites
        "Added to @folder" -> Res.string.added_to_folder
        "Added to download queue" -> Res.string.added_to_download_queue
        "Aggregated search sources" -> Res.string.aggregated_search_sources
        "All local favorites" -> Res.string.all_local_favorites
        "Also save the first image of a chapter" -> Res.string.also_save_the_first_image_of_a_chapter
        "Android, Windows, and macOS use system authentication when available; PIN remains available as a fallback." -> Res.string.android_windows_and_macos_use_system_authentication_when_available_pin_remains_a_4ac42fd0
        "Animate page transitions" -> Res.string.animate_page_transitions
        "Appearance and Security" -> Res.string.appearance_and_security
        "Append chapter comments after the final page" -> Res.string.append_chapter_comments_after_the_final_page
        "Application" -> Res.string.application
        "Application Lock" -> Res.string.application_lock
        "Application lock disabled" -> Res.string.application_lock_disabled
        "Application lock enabled" -> Res.string.application_lock_enabled
        "Application Locked" -> Res.string.application_locked
        "Application Settings" -> Res.string.application_settings
        "Archive selected" -> Res.string.archive_selected
        "Archived @count comics" -> Res.string.archived_count_comics
        "Archives" -> Res.string.archives
        "Are you sure you want to delete the selected comics?" -> Res.string.are_you_sure_you_want_to_delete_the_selected_comics
        "Are you sure you want to delete this comic?" -> Res.string.are_you_sure_you_want_to_delete_this_comic
        "Authenticate to continue" -> Res.string.authenticate_to_continue
        "Authentication failed" -> Res.string.authentication_failed
        "Auto close favorite panel" -> Res.string.auto_close_favorite_panel
        "Auto favorite cover" -> Res.string.auto_favorite_cover
        "Automatically check comic source updates" -> Res.string.automatically_check_comic_source_updates
        "Available" -> Res.string.available
        "Available while the reader is open" -> Res.string.available_while_the_reader_is_open
        "Backup and WebDAV" -> Res.string.backup_and_webdav
        "Blocked comic keywords (one per line)" -> Res.string.blocked_comic_keywords_one_per_line
        "Blocked comment keywords (one per line)" -> Res.string.blocked_comment_keywords_one_per_line
        "Browse @source categories" -> Res.string.browse_source_categories
        "Cancelled" -> Res.string.cancelled
        "Change folder" -> Res.string.change_folder_2de7d6
        "Chapter @chapter" -> Res.string.chapter_chapter
        "Check application releases" -> Res.string.check_application_releases
        "Check comic source updates" -> Res.string.check_comic_source_updates
        "Check now" -> Res.string.check_now_2ce5dd
        "Check updates when app starts" -> Res.string.check_updates_when_app_starts
        "Checked @checked comics and found @updated updates" -> Res.string.checked_checked_comics_and_found_updated_updates
        "Checking" -> Res.string.checking
        "Checking updates" -> Res.string.checking_updates
        "Chinese" -> Res.string.chinese
        "Clear Finished" -> Res.string.clear_finished
        "Click favorite item" -> Res.string.click_favorite_item
        "Close folder selection after a change" -> Res.string.close_folder_selection_after_a_change
        "Cloudflare verification is not complete" -> Res.string.cloudflare_verification_is_not_complete
        "Comic" -> Res.string.comic
        "Comic information" -> Res.string.comic_information
        "Comic source index URL" -> Res.string.comic_source_index_url
        "Comic source not found" -> Res.string.comic_source_not_found
        "Comic Source Settings" -> Res.string.comic_source_settings
        "Comic title, author, or tag" -> Res.string.comic_title_author_or_tag
        "Comment sent" -> Res.string.comment_sent
        "Comments: @count" -> Res.string.comments_count
        "Explore, search, and local favorites" -> Res.string.explore_search_and_local_favorites
        "Content" -> Res.string.content
        "Content and Favorites" -> Res.string.content_and_favorites
        "Content settings saved" -> Res.string.content_settings_saved
        "Content to finish later" -> Res.string.content_to_finish_later
        "Continue Reading" -> Res.string.continue_reading
        "Could not load network favorite folders" -> Res.string.could_not_load_network_favorite_folders
        "Create a folder and add comics before following updates." -> Res.string.create_a_folder_and_add_comics_before_following_updates
        "Create a folder and add comics from the comic details page." -> Res.string.create_a_folder_and_add_comics_from_the_comic_details_page
        "Create, rename, delete, and set the default folder" -> Res.string.create_rename_delete_and_set_the_default_folder
        "Data and Diagnostics" -> Res.string.data_and_diagnostics
        "Delete @count selected chapters?" -> Res.string.delete_count_selected_chapters
        "Delete selected" -> Res.string.delete_selected
        "Deleted @count comics" -> Res.string.deleted_count_comics
        "Device" -> Res.string.device
        "Disabled; set a PIN to enable" -> Res.string.disabled_set_a_pin_to_enable
        "Disable application lock and remove PIN" -> Res.string.disable_application_lock_and_remove_pin
        "Display" -> Res.string.display
        "DNS overrides (one host=address per line)" -> Res.string.dns_overrides_one_host_address_per_line
        "Done" -> Res.string.done
        "Down" -> Res.string.down
        "Download all chapters" -> Res.string.download_all_chapters
        "Download Complete" -> Res.string.download_complete
        "Download Data" -> Res.string.download_data
        "Download Speed" -> Res.string.download_speed
        "Downloads and Cache" -> Res.string.downloads_and_cache
        "Explore pages, categories, and rankings appear here after a source is installed." -> Res.string.explore_pages_categories_and_rankings_appear_here_after_a_source_is_installed
        "Export cancelled" -> Res.string.export_cancelled
        "Export or import settings, accounts, sources, favorites, history and databases." -> Res.string.export_or_import_settings_accounts_sources_favorites_history_and_databases
        "App data import/export, data sync, and comic archive backup" -> Res.string.app_data_import_export_data_sync_and_comic_archive_backup
        "Exported" -> Res.string.exported
        "Exported to @path" -> Res.string.exported_to_path
        "Failed" -> Res.string.failed
        "Failed to initialize application" -> Res.string.failed_to_initialize_application
        "Failed to load" -> Res.string.failed_to_load
        "Failed to load chapter" -> Res.string.failed_to_load_chapter
        "Failed to load comments" -> Res.string.failed_to_load_comments
        "Failed to load details" -> Res.string.failed_to_load_details
        "Failed to load network favorites" -> Res.string.failed_to_load_network_favorites
        "Failed to load ranking" -> Res.string.failed_to_load_ranking
        "Failed to set PIN" -> Res.string.failed_to_set_pin
        "Favorite individual pages" -> Res.string.favorite_individual_pages
        "Favorited in @count folders" -> Res.string.favorited_in_count_folders
        "Filters" -> Res.string.filters
        "Folder already exists" -> Res.string.folder_already_exists
        "Full screen is not available" -> Res.string.full_screen_is_not_available
        "Ignore invalid certificates" -> Res.string.ignore_invalid_certificates
        "Image favorites statistics type" -> Res.string.image_favorites_statistics_type
        "Import CBZ, ZIP, 7Z, or CB7 files, or download chapters from comic details." -> Res.string.import_cbz_zip_7z_or_cb7_files_or_download_chapters_from_comic_details
        "Import method" -> Res.string.import_method
        "Import to Local" -> Res.string.import_to_local
        "Imported @count comics" -> Res.string.imported_count_comics
        "Imported @count comics into @folder" -> Res.string.imported_count_comics_into_folder
        "Imported @favorites favorites, @histories histories and @images image favorites" -> Res.string.imported_favorites_favorites_histories_histories_and_images_image_favorites
        "Imported @imported and skipped @skipped" -> Res.string.imported_imported_and_skipped_skipped
        "Importing" -> Res.string.importing
        "Input does not match the required format" -> Res.string.input_does_not_match_the_required_format
        "Install a comic source, then start from Explore or Search." -> Res.string.install_a_comic_source_then_start_from_explore_or_search
        "Install and enable a source that supports search first." -> Res.string.install_and_enable_a_source_that_supports_search_first
        "Install and manage" -> Res.string.install_and_manage
        "Install from a URL or a JavaScript config file." -> Res.string.install_from_a_url_or_a_javascript_config_file
        "Install one from the source list below." -> Res.string.install_one_from_the_source_list_below
        "Add, update, and manage comic sources" -> Res.string.add_update_and_manage_comic_sources
        "Installed" -> Res.string.installed
        "Installed @name" -> Res.string.installed_name
        "Interaction" -> Res.string.interaction
        "JavaScript" -> Res.string.javascript
        "Japanese" -> Res.string.japanese
        "JS Evaluator" -> Res.string.js_evaluator
        "Keep an independent copy in the configured local library" -> Res.string.keep_an_independent_copy_in_the_configured_local_library
        "Keep for @days days" -> Res.string.keep_for_days_days
        "Keep reader settings independent on this device" -> Res.string.keep_reader_settings_independent_on_this_device
        "Keep the platform status bar visible" -> Res.string.keep_the_platform_status_bar_visible
        "Language, initial page, and automatic history cleanup" -> Res.string.language_initial_page_and_automatic_history_cleanup
        "Last Sync Time" -> Res.string.last_sync_time
        "Layout" -> Res.string.layout
        "Like" -> Res.string.like
        "Linked" -> Res.string.linked
        "Loading" -> Res.string.loading
        "Loading chapter" -> Res.string.loading_chapter
        "Loading comic source list" -> Res.string.loading_comic_source_list
        "Loading network favorites" -> Res.string.loading_network_favorites
        "Local Comics" -> Res.string.local_comics
        "Local library updated: moved @moved, missing @missing" -> Res.string.local_library_updated_moved_moved_missing_missing
        "Logged in" -> Res.string.logged_in
        "Logged out" -> Res.string.logged_out
        "Maintenance" -> Res.string.maintenance
        "Manage comic sources" -> Res.string.manage_comic_sources
        "Manage Favorite Folders" -> Res.string.manage_favorite_folders
        "Manage folders" -> Res.string.manage_folders
        "Migration file saved: @path" -> Res.string.migration_file_saved_path
        "Reading modes, page turning, and reader display" -> Res.string.reading_modes_page_turning_and_reader_display
        "More content" -> Res.string.more_content
        "Move favorite after read" -> Res.string.move_favorite_after_read
        "Moving local comics" -> Res.string.moving_local_comics
        "Network and Storage" -> Res.string.network_and_storage
        "Network favorites updated" -> Res.string.network_favorites_updated
        "Network settings saved" -> Res.string.network_settings_saved
        "New favorite position" -> Res.string.new_favorite_position
        "New Folder Name" -> Res.string.new_folder_name
        "New Name" -> Res.string.new_name
        "New version available: @version" -> Res.string.new_version_available_version
        "Next Page" -> Res.string.next_page
        "No category content" -> Res.string.no_category_content
        "No comic sources" -> Res.string.no_comic_sources
        "No content" -> Res.string.no_content
        "No download tasks" -> Res.string.no_download_tasks
        "No enabled comic sources" -> Res.string.no_enabled_comic_sources
        "No favorite folders" -> Res.string.no_favorite_folders
        "No image favorites" -> Res.string.no_image_favorites
        "No local comics" -> Res.string.no_local_comics
        "No local favorite folders" -> Res.string.no_local_favorite_folders
        "No logs" -> Res.string.no_logs
        "No network favorites" -> Res.string.no_network_favorites
        "No ranking content" -> Res.string.no_ranking_content
        "No result" -> Res.string.no_result
        "No results" -> Res.string.no_results
        "No results found" -> Res.string.no_results_found
        "No searchable comic sources" -> Res.string.no_searchable_comic_sources
        "Offline tasks" -> Res.string.offline_tasks
        "Only applies when multiple images are shown" -> Res.string.only_applies_when_multiple_images_are_shown
        "Open folder is not supported on this platform" -> Res.string.open_folder_is_not_supported_on_this_platform
        "Open release page" -> Res.string.open_release_page
        "Page visibility" -> Res.string.page_visibility
        "Pause All" -> Res.string.pause_all
        "Place local folders before network favorites" -> Res.string.place_local_folders_before_network_favorites
        "Previous" -> Res.string.previous
        "Previous Page" -> Res.string.previous_page
        "Proxy (system/direct/host:port)" -> Res.string.proxy_system_direct_host_port
        "Proxy, DNS, downloads, cache, and local comic storage" -> Res.string.proxy_dns_downloads_cache_and_local_comic_storage
        "Rating: @rating" -> Res.string.rating_rating
        "Reader" -> Res.string.reader
        "Reader Settings" -> Res.string.reader_settings
        "Reading history" -> Res.string.reading_history
        "Recommendations" -> Res.string.recommendations
        "Refresh the comic source index after startup" -> Res.string.refresh_the_comic_source_index_after_startup
        "Reload all installed comic sources" -> Res.string.reload_all_installed_comic_sources
        "Reload sources and evaluate JavaScript" -> Res.string.reload_sources_and_evaluate_javascript
        "Reloaded" -> Res.string.reloaded
        "Remote Path" -> Res.string.remote_path
        "Remove Record" -> Res.string.remove_record
        "Remove Record Only" -> Res.string.remove_record_only
        "Removed from @folder" -> Res.string.removed_from_folder
        "Reply" -> Res.string.reply
        "Reply to @user" -> Res.string.reply_to_user
        "Restore" -> Res.string.restore
        "Restored @count local comics" -> Res.string.restored_count_local_comics
        "Result" -> Res.string.result
        "Resume All" -> Res.string.resume_all
        "Reverse chapters in details and reader" -> Res.string.reverse_chapters_in_details_and_reader
        "Run" -> Res.string.run
        "Run the JavaScript image processor after downloading" -> Res.string.run_the_javascript_image_processor_after_downloading
        "Running" -> Res.string.running
        "Save" -> Res.string.save
        "Save content settings" -> Res.string.save_content_settings
        "Save network settings" -> Res.string.save_network_settings
        "Saved to @path" -> Res.string.saved_to_path
        "Scan" -> Res.string.scan
        "Scanning local comic directory" -> Res.string.scanning_local_comic_directory
        "Score: @score" -> Res.string.score_score
        "Screen rotation is not available" -> Res.string.screen_rotation_is_not_available
        "Search all comic sources" -> Res.string.search_all_comic_sources
        "Search all sources or one source" -> Res.string.search_all_sources_or_one_source
        "Search enabled sources that support search" -> Res.string.search_enabled_sources_that_support_search
        "Search failed" -> Res.string.search_failed
        "Search local comics" -> Res.string.search_local_comics
        "Search Logs" -> Res.string.search_logs
        "Searching @count comic sources" -> Res.string.searching_count_comic_sources
        "Select a folder. Automatic checks run at most once per day; manual checks are always available." -> Res.string.select_a_folder_automatic_checks_run_at_most_once_per_day_manual_checks_are_alwa_ebdaed5c
        "Select chapters from comic details to download them." -> Res.string.select_chapters_from_comic_details_to_download_them
        "Send" -> Res.string.send
        "Send the requested host name during TLS negotiation" -> Res.string.send_the_requested_host_name_during_tls_negotiation
        "Server Address" -> Res.string.server_address
        "Server Name Indication" -> Res.string.server_name_indication
        "Enabled with system authentication and PIN fallback" -> Res.string.enabled_with_system_authentication_and_pin_fallback
        "Set a PIN with at least four digits before enabling the lock." -> Res.string.set_a_pin_with_at_least_four_digits_before_enabling_the_lock
        "Set as Default" -> Res.string.set_as_default
        "Settings saved" -> Res.string.settings_saved
        "Short retention warning; select again to confirm" -> Res.string.short_retention_warning_select_again_to_confirm
        "Show a bookmark badge for local favorites" -> Res.string.show_a_bookmark_badge_for_local_favorites
        "Show comments from the reader" -> Res.string.show_comments_from_the_reader
        "Show local favorites first" -> Res.string.show_local_favorites_first
        "Show reader status information" -> Res.string.show_reader_status_information
        "Show the current and total page" -> Res.string.show_the_current_and_total_page
        "Show the statistics card above image favorites" -> Res.string.show_the_statistics_card_above_image_favorites
        "Single chapter" -> Res.string.single_chapter
        "Single-chapter comic" -> Res.string.single_chapter_comic
        "Some cache files could not be cleared: @error" -> Res.string.some_cache_files_could_not_be_cleared_error
        "Start exploring comics" -> Res.string.start_exploring_comics
        "Start Reading" -> Res.string.start_reading
        "Started @count downloads" -> Res.string.started_count_downloads
        "Starting Venera" -> Res.string.starting_venera
        "Swap previous and next tap areas" -> Res.string.swap_previous_and_next_tap_areas
        "Sync Archive Settings" -> Res.string.sync_archive_settings
        "Sync failed: @error" -> Res.string.sync_failed_error
        "Synchronize this archive address through Data Sync" -> Res.string.synchronize_this_archive_address_through_data_sync
        "System authentication is preferred and PIN is always available as a fallback." -> Res.string.system_authentication_is_preferred_and_pin_is_always_available_as_a_fallback
        "System authentication is unavailable on this platform" -> Res.string.system_authentication_is_unavailable_on_this_platform
        "System authentication succeeded" -> Res.string.system_authentication_succeeded
        "System authentication was cancelled or failed" -> Res.string.system_authentication_was_cancelled_or_failed
        "Tap screen areas to turn pages" -> Res.string.tap_screen_areas_to_turn_pages
        "Target Folder" -> Res.string.target_folder
        "Temporarily zoom the current image" -> Res.string.temporarily_zoom_the_current_image
        "Test system authentication" -> Res.string.test_system_authentication
        "Test Venera application lock" -> Res.string.test_venera_application_lock
        "The backup is ready. Restart the app to finish restoring it." -> Res.string.the_backup_is_ready_restart_the_app_to_finish_restoring_it
        "This chapter has no images" -> Res.string.this_chapter_has_no_images
        "This comic source has no favorite folders" -> Res.string.this_comic_source_has_no_favorite_folders
        "Try another keyword or comic source." -> Res.string.try_another_keyword_or_comic_source
        "Unable to copy image" -> Res.string.unable_to_copy_image
        "Unable to import favorite folder" -> Res.string.unable_to_import_favorite_folder
        "Unable to load image" -> Res.string.unable_to_load_image
        "Unable to save folder" -> Res.string.unable_to_save_folder
        "Unable to share image" -> Res.string.unable_to_share_image
        "Uninstall" -> Res.string.uninstall
        "Uninstalled @name" -> Res.string.uninstalled_name
        "Unlike" -> Res.string.unlike
        "Unlock" -> Res.string.unlock
        "Up" -> Res.string.up
        "Update available" -> Res.string.update_available
        "Updated @name" -> Res.string.updated_name
        "Updated @time" -> Res.string.updated_time
        "Updates available: @count" -> Res.string.updates_available_count
        "Upload Complete" -> Res.string.upload_complete
        "Upload Data" -> Res.string.upload_data
        "Uploaded @time" -> Res.string.uploaded_time
        "Use a login method below to refresh expired credentials." -> Res.string.use_a_login_method_below_to_refresh_expired_credentials
        "Use independent reader settings for this comic" -> Res.string.use_independent_reader_settings_for_this_comic
        "Use only temporarily on a trusted network" -> Res.string.use_only_temporarily_on_a_trusted_network
        "Use the configured proxy for sync and backup" -> Res.string.use_the_configured_proxy_for_sync_and_backup
        "Version" -> Res.string.version
        "View @source ranking" -> Res.string.view_source_ranking
        "View favorites from this source account" -> Res.string.view_favorites_from_this_source_account
        "View and export application logs" -> Res.string.view_and_export_application_logs
        "Write a comment" -> Res.string.write_a_comment
        "Zoom the current image" -> Res.string.zoom_the_current_image
        "Preparing application data" -> Res.string.preparing_application_data
        "Opening the database" -> Res.string.opening_the_database
        "Loading comic sources" -> Res.string.loading_comic_sources
        "Comic source initialization failed; retry from the comic source page" -> Res.string.comic_source_initialization_failed_retry_from_the_comic_source_page
        "Migrating legacy data" -> Res.string.migrating_legacy_data
        "Some legacy data could not be migrated: @stores" -> Res.string.some_legacy_data_could_not_be_migrated_stores
        "Application initialization failed" -> Res.string.application_initialization_failed
        "Artist" -> Res.string.artist
        "Archive files" -> Res.string.archive_files
        "Change PIN and enable" -> Res.string.change_pin_and_enable
        "Deleting" -> Res.string.deleting
        "English" -> Res.string.english
        "Favorited" -> Res.string.favorited
        "Info" -> Res.string.info
        "Install" -> Res.string.install
        "Installing" -> Res.string.installing
        "Load next page" -> Res.string.load_next_page
        "New PIN" -> Res.string.new_pin
        "No comics in this folder" -> Res.string.no_comics_in_this_folder
        "No new updates" -> Res.string.no_new_updates
        "Not favorited" -> Res.string.not_favorited
        "Off" -> Res.string.off
        "On" -> Res.string.on
        "PIN" -> Res.string.pin
        "Queued" -> Res.string.queued
        "Restoring" -> Res.string.restoring
        "Select one or more archive files (cbz, zip, 7z, cb7)." -> Res.string.select_one_or_more_archive_files_cbz_zip_7z_cb7
        "Set PIN and enable" -> Res.string.set_pin_and_enable
        "Simplified Chinese" -> Res.string.simplified_chinese
        "Traditional Chinese" -> Res.string.traditional_chinese
        "Updates only" -> Res.string.updates_only
        "Uploading" -> Res.string.uploading
        "Warning" -> Res.string.warning
        "Webtoon" -> Res.string.webtoon
        "Could not start download" -> Res.string.could_not_start_download
        "Folder is not linked" -> Res.string.folder_is_not_linked
        "Go" -> Res.string.go
        "Imported Favorites" -> Res.string.imported_favorites
        "Invalid favorite folder file" -> Res.string.invalid_favorite_folder_file
        "Load More" -> Res.string.load_more
        "Next Chapter" -> Res.string.next_chapter
        "Operation failed" -> Res.string.operation_failed
        "Page (1-@count)" -> Res.string.page_1_count
        "Previous Chapter" -> Res.string.previous_chapter
        "Rate: @rating" -> Res.string.rate_rating
        "Reader Actions" -> Res.string.reader_actions
        "Screen Rotation" -> Res.string.screen_rotation
        "Source download failed (HTTP @status)" -> Res.string.source_download_failed_http_status
        "Source installation failed" -> Res.string.source_installation_failed
        "The source handled the download request" -> Res.string.the_source_handled_the_download_request
        "Share sheet opened" -> Res.string.share_sheet_opened
        "Folder created" -> Res.string.folder_created
        "Folder renamed" -> Res.string.folder_renamed
        "Moved @count comics" -> Res.string.moved_count_comics
        "Copied @count comics" -> Res.string.copied_count_comics
        else -> null
    }

@Composable
fun localizedString(
    key: String,
    vararg parameters: Pair<String, Any?>,
): String {
    val resource = uiStringResource(key) ?: return interpolateString(key, parameters.toMap())
    return stringResource(resource, *formatArguments(key, parameters.toMap()))
}

suspend fun getLocalizedString(
    key: String,
    parameters: Map<String, Any?> = emptyMap(),
): String {
    val resource = uiStringResource(key) ?: return interpolateString(key, parameters)
    return getString(resource, *formatArguments(key, parameters))
}

private fun formatArguments(
    key: String,
    parameters: Map<String, Any?>,
): Array<Any> =
    when (key) {
        "Selected @a comics" -> {
            arrayOf(parameters["a"] ?: "@a")
        }

        "Imported @a comics, loaded @b pages, received @c comics" -> {
            arrayOf(
                parameters["a"] ?: "@a",
                parameters["b"] ?: "@b",
                parameters["c"] ?: "@c",
            )
        }

        "Remove @c comics from all favorite folders?" -> {
            arrayOf(parameters["c"] ?: "@c")
        }

        "Delete @c comics?" -> {
            arrayOf(parameters["c"] ?: "@c")
        }

        "Delete comic source '@n' ?" -> {
            arrayOf(parameters["n"] ?: "@n")
        }

        "Delete folder '@f' ?" -> {
            arrayOf(parameters["f"] ?: "@f")
        }

        "Imported @count items from previous version" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "Imported @count items; failed: @stores" -> {
            arrayOf(
                parameters["count"] ?: "@count",
                parameters["stores"] ?: "@stores",
            )
        }

        "minAppVersion @version is required" -> {
            arrayOf(parameters["version"] ?: "@version")
        }

        "Comic source not found: @s" -> {
            arrayOf(parameters["s"] ?: "@s")
        }

        "Selected @c comics" -> {
            arrayOf(parameters["c"] ?: "@c")
        }

        "Selected @c chapters" -> {
            arrayOf(parameters["c"] ?: "@c")
        }

        "Added @count comics to download queue." -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "The folder is Linked to @source" -> {
            arrayOf(parameters["source"] ?: "@source")
        }

        "Delete @count selected items?" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "Delete @count selected archives?" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "Delete @count selected images?" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "Group @group" -> {
            arrayOf(parameters["group"] ?: "@group")
        }

        "Chapter @ep" -> {
            arrayOf(parameters["ep"] ?: "@ep")
        }

        "Page @page" -> {
            arrayOf(parameters["page"] ?: "@page")
        }

        "Deleted @a favorite items" -> {
            arrayOf(parameters["a"] ?: "@a")
        }

        "Deleted @a favorite items." -> {
            arrayOf(parameters["a"] ?: "@a")
        }

        "Calculate your favorite from @a comics and @b images" -> {
            arrayOf(
                parameters["a"] ?: "@a",
                parameters["b"] ?: "@b",
            )
        }

        "Page @a" -> {
            arrayOf(parameters["a"] ?: "@a")
        }

        "@a Cover" -> {
            arrayOf(parameters["a"] ?: "@a")
        }

        "Delete @a images" -> {
            arrayOf(parameters["a"] ?: "@a")
        }

        "@a - @b" -> {
            arrayOf(parameters["a"] ?: "@a", parameters["b"] ?: "@b")
        }

        "Added @c comics to download queue." -> {
            arrayOf(parameters["c"] ?: "@c")
        }

        "@a and @b more" -> {
            arrayOf(parameters["a"] ?: "@a", parameters["b"] ?: "@b")
        }

        "Imported @a comics" -> {
            arrayOf(parameters["a"] ?: "@a")
        }

        "@c updates" -> {
            arrayOf(parameters["c"] ?: "@c")
        }

        "Refresh Completed: Success @success, Failed @failed, Skipped @skipped" -> {
            arrayOf(
                parameters["success"] ?: "@success",
                parameters["failed"] ?: "@failed",
                parameters["skipped"] ?: "@skipped",
            )
        }

        "@a archives · @b" -> {
            arrayOf(parameters["a"] ?: "@a", parameters["b"] ?: "@b")
        }

        "Success: @a" -> {
            arrayOf(parameters["a"] ?: "@a")
        }

        "Skipped: @a" -> {
            arrayOf(parameters["a"] ?: "@a")
        }

        "Failed: @a" -> {
            arrayOf(parameters["a"] ?: "@a")
        }

        "Success: @a, Failed: @b" -> {
            arrayOf(parameters["a"] ?: "@a", parameters["b"] ?: "@b")
        }

        "Deleted: @a, Failed: @b" -> {
            arrayOf(parameters["a"] ?: "@a", parameters["b"] ?: "@b")
        }

        "Version @version" -> {
            arrayOf(parameters["version"] ?: "@version")
        }

        "Current version is @version" -> {
            arrayOf(parameters["version"] ?: "@version")
        }

        "; @count errors" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "; @failed failed" -> {
            arrayOf(parameters["failed"] ?: "@failed")
        }

        "@count chapters" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "@count comics" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "@count favorite images" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "@count likes" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "@count pages" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "@updates updates · @count comics" -> {
            arrayOf(
                parameters["updates"] ?: "@updates",
                parameters["count"] ?: "@count",
            )
        }

        "Added @count comics to favorites" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "Added to @folder" -> {
            arrayOf(parameters["folder"] ?: "@folder")
        }

        "Archived @count comics" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "Browse @source categories" -> {
            arrayOf(parameters["source"] ?: "@source")
        }

        "Chapter @chapter" -> {
            arrayOf(parameters["chapter"] ?: "@chapter")
        }

        "Checked @checked comics and found @updated updates" -> {
            arrayOf(
                parameters["checked"] ?: "@checked",
                parameters["updated"] ?: "@updated",
            )
        }

        "Comments: @count" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "Delete @count selected chapters?" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "Deleted @count comics" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "Exported to @path" -> {
            arrayOf(parameters["path"] ?: "@path")
        }

        "Favorited in @count folders" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "Imported @count comics" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "Imported @count comics into @folder" -> {
            arrayOf(
                parameters["count"] ?: "@count",
                parameters["folder"] ?: "@folder",
            )
        }

        "Imported @favorites favorites, @histories histories and @images image favorites" -> {
            arrayOf(
                parameters["favorites"] ?: "@favorites",
                parameters["histories"] ?: "@histories",
                parameters["images"] ?: "@images",
            )
        }

        "Imported @imported and skipped @skipped" -> {
            arrayOf(
                parameters["imported"] ?: "@imported",
                parameters["skipped"] ?: "@skipped",
            )
        }

        "Installed @name" -> {
            arrayOf(parameters["name"] ?: "@name")
        }

        "Keep for @days days" -> {
            arrayOf(parameters["days"] ?: "@days")
        }

        "Local library updated: moved @moved, missing @missing" -> {
            arrayOf(
                parameters["moved"] ?: "@moved",
                parameters["missing"] ?: "@missing",
            )
        }

        "Migration file saved: @path" -> {
            arrayOf(parameters["path"] ?: "@path")
        }

        "New version available: @version" -> {
            arrayOf(parameters["version"] ?: "@version")
        }

        "Rating: @rating" -> {
            arrayOf(parameters["rating"] ?: "@rating")
        }

        "Removed from @folder" -> {
            arrayOf(parameters["folder"] ?: "@folder")
        }

        "Reply to @user" -> {
            arrayOf(parameters["user"] ?: "@user")
        }

        "Restored @count local comics" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "Saved to @path" -> {
            arrayOf(parameters["path"] ?: "@path")
        }

        "Score: @score" -> {
            arrayOf(parameters["score"] ?: "@score")
        }

        "Searching @count comic sources" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "Some cache files could not be cleared: @error" -> {
            arrayOf(parameters["error"] ?: "@error")
        }

        "Started @count downloads" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "Sync failed: @error" -> {
            arrayOf(parameters["error"] ?: "@error")
        }

        "Uninstalled @name" -> {
            arrayOf(parameters["name"] ?: "@name")
        }

        "Updated @name" -> {
            arrayOf(parameters["name"] ?: "@name")
        }

        "Updated @time" -> {
            arrayOf(parameters["time"] ?: "@time")
        }

        "Updates available: @count" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "Uploaded @time" -> {
            arrayOf(parameters["time"] ?: "@time")
        }

        "View @source ranking" -> {
            arrayOf(parameters["source"] ?: "@source")
        }

        "Some legacy data could not be migrated: @stores" -> {
            arrayOf(parameters["stores"] ?: "@stores")
        }

        "Page (1-@count)" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "Rate: @rating" -> {
            arrayOf(parameters["rating"] ?: "@rating")
        }

        "Source download failed (HTTP @status)" -> {
            arrayOf(parameters["status"] ?: "@status")
        }

        "Moved @count comics" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        "Copied @count comics" -> {
            arrayOf(parameters["count"] ?: "@count")
        }

        else -> {
            emptyArray()
        }
    }

private fun interpolateString(
    key: String,
    parameters: Map<String, Any?>,
): String =
    parameters.entries.fold(key) { value, (name, replacement) ->
        value.replace("@$name", replacement.toString())
    }
